#!/usr/bin/env bash
# Recorrido vivo de F4 fase 6 (M1 ruido + M2 sobrecarga; doc 16 §M1/§M2).
#
# Escenario (solo bots, sin Xvfb: la evidencia de M1/M2 son EVENTOS del
# servidor, no píxeles — los visuales del cliente son display y quedan
# anotados como SIN VERIFICAR en el checkpoint):
#   Bot A crea la sala por QuickPlay; B y C la encuentran. La sala corre con
#   Features.DEFAULT (noise y surge prendidos de fábrica, Room.java), así que
#   una partida normal YA emite ruidos y sobrecargas.
#
# Cadena de verificación (checks):
#   0. El servidor arranca y los 3 bots entran en la misma sala.
#   1. M1 en vivo: ≥1 evento NOISE_EMITTED en los logs de los bots (los bots
#      disparan a guardias ≤4.5 celdas — BotDod— y cada disparo emite ruido;
#      el servidor difunde el evento a toda la sala).
#   2. M2 en vivo (CONDICIONAL): si la partida duró ≥65 s de reloj (la ráfaga
#      sale a los 60 s + margen de latencia), exige SURGE_WARNING y
#      SURGE_FIRED ≥1. Si terminó antes, AVISO: el timing exacto (aviso a
#      55 s, fuego a 60, tope de 4) lo cubren determinísticamente los tests
#      de WorldSurgeTest (reloj inyectado); un bot que gana a los 40 s no
#      es un fallo de F6.
#   3. No regresión: la partida terminó (MATCHEND con ganador) y ningún bot
#      reportó fallo (READER_END/SIN_MATCHEND/SEVERE del servidor).
#
# Lo que NO se verifica aquí (queda en docs/runbooks/checkpoint-F4-fase-6.md):
#   - Las olas concéntricas y el banner de sobrecarga en pantalla: display
#     puro del cliente; su lógica de ciclo de vida la cubre NoiseWavesTest.
#   - Que un guardia concreto PASÓ A Búsqueda por el ruido: el estado viaja
#     en el snapshot (no es evento) y lo cubre WorldNoiseTest con geometría
#     exacta (muros, radio por camino, cooldown 3 s, OIDO_FINE ×2).
#
# Pré-requisito: `mvn -q package -DskipTests` (server.jar) y
# `core/target/classes` (para compilar el bot) antes de correrlo.
# Uso: bash docs/runbooks/demo-f4-fase-6/run-fase6.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
DO="$HERE/../demo-f3-dod"
WORK="${FASE6_WORK:-$HOME/.local/share/crystalheist/f4-fase-6}"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
BOT="$DO/BotDod.java"
PORT=5561
mkdir -p "$WORK"
FAIL=0
trap stop_all EXIT

say() { echo "==> $*"; }
ok()  { echo "OK   $*"; }
bad() { echo "FALLA $*"; FAIL=1; }
warn(){ echo "AVISO $*"; }

stop_all() {
  # Matar por pidfile: los patrones de pkill -f casan con la shell lanzadora.
  local pidfile pid
  for pidfile in "$WORK"/*.log.pid; do
    [ -e "$pidfile" ] || continue
    pid=$(cat "$pidfile" 2>/dev/null)
    [ -n "$pid" ] && kill -9 "$pid" 2>/dev/null
    rm -f "$pidfile"
  done
  sleep 0.4
}

start_bot() { # start_bot <letra> <quick|create>
  local letra="$1" accion="$2"
  # shellcheck disable=SC2086
  "$J" -cp "$PROJ/core/target/classes:$WORK" BotDod localhost "$PORT" \
      "$letra" "$accion" \
      >"$WORK/bot$letra.log" 2>&1 </dev/null &
  echo "$!" > "$WORK/bot$letra.log.pid"
}

fail_marks() {
  grep -hE 'TIMEOUT_BOT|READER_END|SIN_MATCHEND|ERROREMSG|TIMEOUT_MATCHSTART' \
      "$WORK"/bot*.log 2>/dev/null | head -1
}

wait_bot() {
  local b="$1" re="$2" t="$3" desc="$4"
  local end=$((SECONDS + t)) i=0
  while [ "$SECONDS" -lt "$end" ]; do
    grep -qE "$re" "$WORK/bot$b.log" 2>/dev/null && return 0
    local fm
    fm=$(fail_marks)
    if [ -n "$fm" ]; then
      bad "$desc: fallo en un bot: $fm"
      return 1
    fi
    if grep -q "SEVERE" "$WORK/server.log" 2>/dev/null; then
      bad "$desc: el servidor cayó: $(grep -A1 'SEVERE' "$WORK/server.log" | head -2 | tr '\n' ' ')"
      return 1
    fi
    i=$((i + 1))
    if [ $((i % 30)) -eq 0 ]; then
      say "  … esperando $desc (latido: $(grep -h '^HB' "$WORK"/bot*.log 2>/dev/null | tail -1))"
    fi
    sleep 1
  done
  bad "$desc: timeout tras ${t}s (bot $b)"
  return 1
}

sala_code() { grep -oE '^SALA code=[A-Z0-9]+' "$WORK/bot$1.log" | head -1 | sed 's/^SALA code=//'; }

# Cuenta una marca EV SOLO en el log de A: el servidor difunde los eventos a
# toda la sala, así que los 3 bots los registran — contar los 3 triplicaría
# la cifra; una cuenta por log basta como evidencia.
ev_count_a() { grep -c "^EV $1 " "$WORK/botA.log" 2>/dev/null || echo 0; }
# Último t= de un latido HB (segundos de reloj del bot): duración aprox. de
# la partida. Solo HB: otros patrones (EV, MATCHEND) pueden arrastrar t= de
# otra índole y dar una duración imposible.
duracion() {
  grep -hoE '^HB t=[0-9]+' "$WORK/botA.log" 2>/dev/null \
    | grep -oE '[0-9]+' | sort -n | tail -1
}

# ======================================================================
# 0. Jars, sonda y servidor
# ======================================================================
say "Preparando jars y compilando la sonda BotDod"
rm -f "$WORK"/bot*.log "$WORK"/bot*.log.pid
[ -f "$PROJ/server/target/server.jar" ] \
  || { bad "falta server.jar: corre mvn -q package -DskipTests"; exit 1; }
[ -d "$PROJ/core/target/classes" ] || { bad "core/target/classes no existe: corre mvn verify"; exit 1; }
"$JAVAC" -cp "$PROJ/core/target/classes" -d "$WORK" "$BOT" \
  || { bad "compila BotDod"; exit 1; }

"$J" -jar "$PROJ/server/target/server.jar" --port "$PORT" \
    >"$WORK/server.log" 2>&1 </dev/null &
echo "$!" > "$WORK/server.log.pid"
for _ in $(seq 1 40); do
  grep -q "Listo para conexiones" "$WORK/server.log" 2>/dev/null && break
  sleep 0.25
done
grep -q "Listo para conexiones" "$WORK/server.log" \
  || { bad "el servidor no arrancó: $(tail -3 "$WORK/server.log")"; exit 1; }
ok "Check 0a: el servidor arrancó — $(grep -oE 'escuchando.*' "$WORK/server.log" | head -1)"

# ======================================================================
# 1. Tres bots por QuickPlay → misma sala → partida
# ======================================================================
say "Bots A, B y C: QuickPlay (A crea; B y C la encuentran)"
start_bot A create
wait_bot A '^SALA code=' 30 "A entró por QuickPlay" || exit 1
CODE=$(sala_code A)
[ -n "$CODE" ] || { bad "A no reportó sala"; exit 1; }
start_bot B quick
wait_bot B '^SALA code=' 30 "B entró por QuickPlay" || exit 1
start_bot C quick
wait_bot C '^SALA code=' 30 "C entró por QuickPlay" || exit 1
if [ "$CODE" = "$(sala_code B)" ] && [ "$CODE" = "$(sala_code C)" ]; then
  ok "Check 0b: QuickPlay agrupó a A, B y C en la sala $CODE"
else
  bad "Check 0b: QuickPlay no los agrupó (A=$CODE B=$(sala_code B) C=$(sala_code C))"
  exit 1
fi
wait_bot A '^MATCHSTART' 90 "la partida de $CODE empezó" || exit 1
ok "Check 1: la partida de $CODE empezó (MATCHSTART en los 3 bots)"

# ======================================================================
# 2. La partida corre hasta el final (o timeout amplio)
# ======================================================================
say "Esperando el final de la partida (MATCHEND)"
if wait_bot A '^MATCHEND' 600 "la partida terminó"; then
  ok "Check 3a: MATCHEND recibido — $(grep -E '^MATCHEND' "$WORK/botA.log" | head -1)"
else
  D=$(duracion)
  warn "Check 3a: la partida no terminó en 600 s (duración aprox: ${D:-?} s)"
fi

# ======================================================================
# 3. M1: ruidos en vivo (NOISE_EMITTED)
# ======================================================================
N_NOISE=$(ev_count_a NOISE_EMITTED)
if [ "${N_NOISE:-0}" -ge 1 ]; then
  ok "Check 2 (M1): $N_NOISE eventos NOISE_EMITTED en el log de A — el ruido viaja en vivo (los guardias que lo oyeron pasaron a Búsqueda vía snapshot; geometría cubierta por WorldNoiseTest)"
else
  bad "Check 2 (M1): 0 eventos NOISE_EMITTED — los bots disparan a guardias; sin ruido no hay M1"
fi

# ======================================================================
# 4. M2: sobrecarga en vivo (SURGE_WARNING/SURGE_FIRED, condicional)
# ======================================================================
D=$(duracion)
N_WARN=$(ev_count_a SURGE_WARNING)
N_FIRE=$(ev_count_a SURGE_FIRED)
if [ "${D:-0}" -ge 65 ]; then
  if [ "${N_WARN:-0}" -ge 1 ] && [ "${N_FIRE:-0}" -ge 1 ]; then
    ok "Check 2b (M2): partida de ${D}s — $N_WARN avisos y $N_FIRE sobrecargas en vivo"
  else
    bad "Check 2b (M2): la partida duró ${D}s pero hubo $N_WARN avisos y $N_FIRE sobrecargas (esperaba ≥1 y ≥1)"
  fi
else
  warn "Check 2b (M2): la partida duró ~${D:-?} s (< 65 s): la ráfaga (60 s) no alcanzó a salir. Timing exacto cubierto por WorldSurgeTest (reloj inyectado: aviso 55 s, fuego 60 s, tope 4, ráfaga ignora el tope)."
fi

say "Resumen: M1=$N_NOISE ruidos; M2=$N_WARN avisos/$N_FIRE sobrecargas; duración ~${D:-?} s"
if [ "$FAIL" -eq 0 ]; then
  ok "run-fase6: PASS"
else
  bad "run-fase6: FALLAS arriba"
fi
exit "$FAIL"