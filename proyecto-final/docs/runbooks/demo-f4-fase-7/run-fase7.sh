#!/usr/bin/env bash
# Recorrido vivo de F4 fase 7 (M4 líder marcado + M5 cristal mayor; doc 16
# §M4/§M5).
#
# Escenario (solo bots, sin Xvfb: la evidencia de M4/M5 son EVENTOS y el
# snapshot del servidor, no píxeles — los visuales del cliente son display y
# quedan anotados como SIN VERIFICAR en el checkpoint):
#   Bot A crea la sala con -Dbot.big: es el anfitrión y manda
#   SetMatchOptions con bigCrystal prendido (bit 4) ANTES de listarse — el
#   servidor procesa la cola en orden, así la opción llega antes del arranque.
#   B y C la encuentran por QuickPlay. leaderMark viene prendido de fábrica
#   (Features.DEFAULT), así que una partida normal YA marca al líder.
#
# Cadena de verificación (checks):
#   0. El servidor arranca y los 3 bots entran en la misma sala; A confirmó
#      el envío de las opciones (marca OPCIONES big=true).
#   1. M4 en vivo: ≥1 evento LEADER_MARKED en el log de A (los bots depositan;
#      al cruzar el total 6 el líder se marca — Features.DEFAULT lo trae
#      prendido). Condicional: si la partida terminó sin ganador (límite de
#      tiempo sin depósitos — raro con bots), AVISO en vez de fallo; la
#      lógica exacta (umbral, traspaso, cancelación, empate) la cubre
#      WorldLeaderTest con reloj y totales exactos.
#   2. M5 en vivo (CONDICIONAL): si la partida duró ≥65 s de reloj (la ráfaga
#      sale a los 60 s + margen), exige ≥1 marca MAYOR (cristal kind=3 visto
#      en el snapshot por los bots) y SURGE_FIRED ≥1. Si terminó antes, AVISO:
#      el timing y el valor (depósito +3, derrame, peso ×3) los cubren
#      determinísticamente WorldBigCrystalTest.
#   3. No regresión: la partida terminó con ganador y ningún bot reportó
#      fallo (READER_END/SIN_MATCHEND/SEVERE del servidor).
#
# Lo que NO se verifica aquí (queda en docs/runbooks/checkpoint-F4-fase-7.md):
#   - La flecha pulsante de borde, el ícono «Marcado» y el cristal grande
#     pintado: display puro del cliente (la decisión y los datos viajan en
#     eventos y snapshot; el ciclo de vida de las olas/banner lo cubren sus
#     tests de F6 y el kind viaja validado por MessageCodecRoundTripTest).
#
# Pré-requisito: `mvn -q package -DskipTests` (server.jar) y
# `core/target/classes` (para compilar el bot) antes de correrlo.
# Uso: bash docs/runbooks/demo-f4-fase-7/run-fase7.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
DO="$HERE/../demo-f3-dod"
WORK="${FASE7_WORK:-$HOME/.local/share/crystalheist/f4-fase-7}"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
BOT="$DO/BotDod.java"
PORT=5562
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
  # -Dbot.big=true solo para A (el anfitrión): enciende bigCrystal vía
  # SetMatchOptions antes de listarse (ver handle en BotDod). OJO: hace
  # falta el =true — Boolean.getBoolean parsea el valor de la propiedad y
  # -Dbot.big a secas la deja como cadena vacía (false).
  local jvm_args=()
  [ "$letra" = "A" ] && jvm_args=(-Dbot.big=true)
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
# la cifra; una cuenta por log basta como evidencia.
ev_count_a() { grep -c "^EV $1 " "$WORK/botA.log" 2>/dev/null || echo 0; }
# Cristales mayores VISTOS (ids únicos en los 3 logs: cada bot reporta el
# mismo cristal con el mismo id).
mayores_unicos() { grep -h '^MAYOR ' "$WORK"/bot*.log 2>/dev/null \
  | grep -oE 'id=[0-9]+' | sort -u | wc -l; }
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
# 1. Tres bots: A crea (con -Dbot.big), B y C por QuickPlay
# ======================================================================
say "Bot A crea la sala con -Dbot.big; B y C la encuentran por QuickPlay"
start_bot A create
wait_bot A '^SALA code=' 30 "A entró por QuickPlay" || exit 1
CODE=$(sala_code A)
[ -n "$CODE" ] || { bad "A no reportó sala"; exit 1; }
if grep -q '^OPCIONES big=true' "$WORK/botA.log"; then
  ok "Check 0b: A (anfitrión) mandó SetMatchOptions con bigCrystal prendido"
else
  bad "Check 0b: A no reportó el envío de opciones (sin OPCIONES big=true)"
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
# 3. M4: líder marcado en vivo (LEADER_MARKED, condicional por ganador)
# ======================================================================
N_LEADER=$(ev_count_a LEADER_MARKED)
WIN=$(grep -E '^MATCHEND' "$WORK/botA.log" | head -1 | grep -oE 'winner=[0-9]+' | cut -d= -f2)
if [ "${N_LEADER:-0}" -ge 1 ]; then
  ok "Check 2 (M4): $N_LEADER eventos LEADER_MARKED en el log de A — el líder se marcó en vivo (flecha/ícono los pinta el cliente; umbral, traspaso, cancelación y empate cubiertos por WorldLeaderTest)"
elif [ "${WIN:-x}" != "-1" ]; then
  bad "Check 2 (M4): hay ganador ($WIN) pero 0 LEADER_MARKED — con depósitos ≥10 el total cruzó 6 y la marca debía salir"
else
  warn "Check 2 (M4): la partida no tuvo ganador y 0 LEADER_MARKED (sin depósitos ≥6 no hay nada que marcar). Lógica exacta cubierta por WorldLeaderTest."
fi

# ======================================================================
# 4. M5: cristal mayor en vivo (MAYOR + SURGE_FIRED, condicional)
# ======================================================================
D=$(duracion)
N_MAYORES=$(mayores_unicos)
N_FIRE=$(ev_count_a SURGE_FIRED)
if [ "${D:-0}" -ge 65 ]; then
  if [ "${N_MAYORES:-0}" -ge 1 ] && [ "${N_FIRE:-0}" -ge 1 ]; then
    ok "Check 2b (M5): partida de ${D}s — $N_MAYORES cristal(es) mayor(es) kind=3 vistos en el snapshot y $N_FIRE sobrecarga(s) en vivo"
  else
    bad "Check 2b (M5): la partida duró ${D}s pero hubo $N_MAYORES mayores y $N_FIRE sobrecargas (esperaba ≥1 y ≥1)"
  fi
else
  warn "Check 2b (M5): la partida duró ~${D:-?} s (< 65 s): la ráfaga con el cristal mayor (60 s) no alcanzó a salir. Valor/peso/depósito/derrame cubiertos por WorldBigCrystalTest (reloj inyectado)."
fi

say "Resumen: M4=$N_LEADER marcas; M5=$N_MAYORES mayores/$N_FIRE sobrecargas; duración ~${D:-?} s"
if [ "$FAIL" -eq 0 ]; then
  ok "run-fase7: PASS"
else
  bad "run-fase7: hay checks en rojo (ver FALLA arriba)"
fi
exit "$FAIL"