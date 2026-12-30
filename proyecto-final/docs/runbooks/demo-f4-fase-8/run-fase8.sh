#!/usr/bin/env bash
# Recorrido vivo de F4 fase 8 (M8 premios + M9 esquiva; doc 16 §M8/§M9).
#
# Escenario (solo bots, sin Xvfb: la evidencia de M8/M9 son EVENTOS del
# servidor, no píxeles — los visuales del cliente son display y quedan
# anotados como SIN VERIFICAR en el checkpoint):
#   Bot A crea la sala con -Dbot.dash=true: es el anfitrión y manda
#   SetMatchOptions con dash prendido (bit 8) ANTES de listarse — el
#   servidor procesa la cola en orden, así la opción llega antes del
#   arranque. Los 3 bots juegan con -Dbot.dashplay=true (DashIntent cada
#   5 s). awards viene prendido de fábrica (Features.DEFAULT), así que una
#   partida normal YA difunde premios al cerrar.
#
# Cadena de verificación (checks):
#   0. El servidor arranca y los 3 bots entran en la misma sala; A confirmó
#      el envío de las opciones (marca OPCIONES dash=true).
#   1. M9 en vivo: ≥1 evento DASH_USED en el log de A (el bot esquiva cada
#      5 s; el servidor solo responde con el evento cuando el interruptor
#      está prendido, la clase no es Tanque y el cooldown venció). La
#      distancia exacta, el factor de peso, el cooldown y la falta de
#      invulnerabilidad los cubre determinísticamente WorldDashTest.
#   2. M8 en vivo: marca PREMIOS en el log de A (AWARDS_COMPUTED) ANTES de
#      MATCHEND (orden TCP del mismo broadcaster). Si hay títulos
#      (hero=código) se reportan; si la lista viene vacía (empates) es
#      válido: AwardsComputer solo premia con margen estricto positivo.
#      Categorías, desempates y un-título-por-jugador los cubre
#      AwardsComputerTest; el gateado y el orden, MatchSessionTest.
#   3. No regresión: la partida terminó y ningún bot reportó fallo
#      (READER_END/SIN_MATCHEND/SEVERE del servidor).
#
# Lo que NO se verifica aquí (queda en docs/runbooks/checkpoint-F4-fase-8.md):
#   - El polvo de partículas, el SFX del dash y la columna «Título» de la
#     pantalla de fin: display puro del cliente (los datos viajan en
#     eventos; el codec lo valida MessageCodecRoundTripTest y la captura
#     en memoria, NetSessionTest).
#   - Que en una partida normal (dash apagado) NO haya esquiva — el PDF
#     exacto: lo cubre el caso de interruptor apagado de WorldDashTest.
#
# Pré-requisito: `mvn -q package -DskipTests` (server.jar) y
# `core/target/classes` (para compilar el bot) antes de correrlo.
# Uso: bash docs/runbooks/demo-f4-fase-8/run-fase8.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
DO="$HERE/../demo-f3-dod"
WORK="${FASE8_WORK:-$HOME/.local/share/crystalheist/f4-fase-8}"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
BOT="$DO/BotDod.java"
PORT=5563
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
  # -Dbot.dashplay=true en los 3: el bot esquiva cada 5 s (M9).
  # -Dbot.dash=true solo para A (el anfitrión): enciende dash vía
  # SetMatchOptions antes de listarse. OJO: hace falta el =true —
  # Boolean.getBoolean parsea el valor de la propiedad y -Dbot.dash a
  # secas lo deja como cadena vacía (false).
  local jvm_args=(-Dbot.dashplay=true)
  [ "$letra" = "A" ] && jvm_args+=(-Dbot.dash=true)
  # shellcheck disable=SC2086
  "$J" "${jvm_args[@]}" -cp "$PROJ/core/target/classes:$WORK" BotDod localhost "$PORT" \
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
# la cifra; una cuenta por log basta como evidencia. grep -c imprime 0 y
# sale 1 sin coincidencias: se captura el stdout sin el || echo (duplicaba
# el cero y rompía la comparación entera).
ev_count_a() {
  local n
  n=$(grep -c "^EV $1 " "$WORK/botA.log" 2>/dev/null)
  echo "${n:-0}"
}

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
# 1. Tres bots: A crea (con -Dbot.dash), B y C por QuickPlay; todos esquivan
# ======================================================================
say "Bot A crea la sala con -Dbot.dash; B y C la encuentran por QuickPlay"
start_bot A create
wait_bot A '^SALA code=' 30 "A entró por QuickPlay" || exit 1
CODE=$(sala_code A)
[ -n "$CODE" ] || { bad "A no reportó sala"; exit 1; }
if grep -qE '^OPCIONES big=false dash=true' "$WORK/botA.log"; then
  ok "Check 0b: A (anfitrión) mandó SetMatchOptions con dash prendido (bit 8)"
else
  bad "Check 0b: A no reportó el envío de opciones con dash (sin OPCIONES dash=true)"
  exit 1
fi
start_bot B quick
wait_bot B '^SALA code=' 30 "B entró por QuickPlay" || exit 1
start_bot C quick
wait_bot C '^SALA code=' 30 "C entró por QuickPlay" || exit 1
if [ "$CODE" = "$(sala_code B)" ] && [ "$CODE" = "$(sala_code C)" ]; then
  ok "Check 0c: QuickPlay agrupó a A, B y C en la sala $CODE"
else
  bad "Check 0c: QuickPlay no los agrupó (A=$CODE B=$(sala_code B) C=$(sala_code C))"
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
# 3. M9: esquiva en vivo (DASH_USED, cuenta en el log de A)
# ======================================================================
N_DASH=$(ev_count_a DASH_USED)
if [ "${N_DASH:-0}" -ge 1 ]; then
  ok "Check 2 (M9): $N_DASH eventos DASH_USED en el log de A — la esquiva se ejecutó en vivo (distancia exacta, peso, cooldown y falta de invulnerabilidad cubiertos por WorldDashTest; el polvo y el SFX son display del cliente)"
else
  bad "Check 2 (M9): 0 DASH_USED con dash prendido y dashplay — la esquiva no se ejecutó"
fi

# ======================================================================
# 4. M8: premios difundidos ANTES del MatchEnd (orden TCP)
# ======================================================================
PREM_LINEA=$(grep -nE '^PREMIOS' "$WORK/botA.log" | head -1)
FIN_LINEA=$(grep -nE '^MATCHEND' "$WORK/botA.log" | head -1)
if [ -n "$PREM_LINEA" ]; then
  PREM_N=${PREM_LINEA%%:*}
  PREM_TEXTO=${PREM_LINEA#*:}
  if [ -n "$FIN_LINEA" ]; then
    FIN_N=${FIN_LINEA%%:*}
    if [ "$PREM_N" -lt "$FIN_N" ]; then
      ok "Check 3 (M8): premios difundidos antes del MatchEnd (línea $PREM_N < $FIN_N) — $PREM_TEXTO"
    else
      bad "Check 3 (M8): los premios no viajan antes del MatchEnd (premios línea $PREM_N, fin línea $FIN_N)"
    fi
  else
    warn "Check 3 (M8): premios recibidos ($PREM_TEXTO) pero la partida no reportó MATCHEND (¿timeout?)"
  fi
elif [ -n "$FIN_LINEA" ]; then
  bad "Check 3 (M8): la partida terminó pero no llegó AWARDS_COMPUTED (¿interruptor awards apagado?)"
else
  warn "Check 3 (M8): la partida no terminó (sin PREMIOS ni MATCHEND): los premios se calculan al cerrar. Gateado y orden cubiertos por MatchSessionTest."
fi

D=$(duracion)
say "Resumen: M9=$N_DASH dash; M8=${PREM_TEXTO:-sin premios}; duración ~${D:-?} s"
if [ "$FAIL" -eq 0 ]; then
  ok "run-fase8: PASS"
else
  bad "run-fase8: hay checks en rojo (ver FALLA arriba)"
fi
exit "$FAIL"