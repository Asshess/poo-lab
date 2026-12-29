#!/usr/bin/env bash
# Humo GRÁFICO de F4 fase 9 (M6 barriles + M7 sabueso/cámaras, doc 16):
# el cliente real (libGDX en Xvfb) juega una partida completa con barrels y
# guardVariety prendidos y se comprueba que renderiza sin romperse — la
# evidencia dura (eventos, snapshot, rotación del cono, sabueso a los 180 s)
# la da run-fase9.sh (bots headless); esto añade la pantalla real.
#
# Escenario:
#   Bot A crea la sala con -Dbot.barrels=true -Dbot.gvar=true (anfitrión:
#   SetMatchOptions con barrels bit 6 + guardVariety bit 7 antes de
#   listarse) y -Dbot.barrelplay=true; Bot B la encuentra por QuickPlay con
#   -Dbot.barrelplay=true (3ª plaza: la Extracción arranca con las 3 llenas y
#   listas). Ana = cliente gráfico: ENTER (QuickPlay → sala de A) y R (lista).
#   Con barrelplay NADIE deposita: la partida sigue viva más allá de los
#   180 s y el sabueso aparece.
#
# Checks:
#   0. Servidor + Xvfb + 2 bots + Ana en la misma sala; MATCHSTART con 3.
#   1. La partida corre ≥190 s (sabueso) sin que el cliente caiga: proceso
#      vivo, sin Exception/SEVERE en el log del cliente ni SEVERE en el del
#      servidor, sin marcas de fallo en los bots.
#   2. Capturas en capturas/ (inicio + tres tras el sabueso) y conteo de
#      píxeles BARREL (#c2452d) y SABUESO (#c44dff) con scan_fase9.py —
#      MEJOR ESFUERZO: Ana nace en un spawn y los barriles/sabueso pueden
#      quedar fuera de su vista; un conteo >0 es evidencia visual directa,
#      0 se reporta como «fuera de vista» (no es fallo: los datos viajan en
#      el grid/snapshot y run-fase9.sh los verifica del lado servidor).
#
# Lo que NO verifica (queda en docs/runbooks/checkpoint-F4-fase-9.md):
#   - El cono de la cámara en pantalla: translúcido y giratorio, difícil de
#     discriminar por píxeles; su rotación y alerta se verifican en
#     run-fase9.sh (ang0 entre latidos) y WorldGuardVarietyTest.
#   - La cadena entre barriles vecinos en vivo (WorldBarrelTest).
#
# Pré-requisito: `mvn -q package -DskipTests` (server.jar y client.jar).
# Uso: bash docs/runbooks/demo-f4-fase-9/run-graphical.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
F2="$HERE/../demo-f2-fase-5"
DO="$HERE/../demo-f3-dod"
WORK="${FASE9G_WORK:-$HOME/.local/share/crystalheist/f4-fase-9-graph}"
CAP="$HERE/capturas"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
XD="$F2/xd.py"
SCAN="$HERE/scan_fase9.py"
PORT=5564
export DISPLAY=:95
mkdir -p "$WORK" "$CAP"
FAIL=0
trap stop_all EXIT

say() { echo "==> $*"; }
ok()  { echo "OK   $*"; }
bad() { echo "FALLA $*"; FAIL=1; }
warn(){ echo "AVISO $*"; }

stop_all() {
  # Matar por pidfile: los patrones de pkill -f casan con la shell lanzadora.
  local pidfile pid
  for pidfile in "$WORK"/*.log.pid "$WORK"/xvfb.pid; do
    [ -e "$pidfile" ] || continue
    pid=$(cat "$pidfile" 2>/dev/null)
    [ -n "$pid" ] && kill -9 "$pid" 2>/dev/null
    rm -f "$pidfile"
  done
  sleep 0.4
}

cleanup_stale_x_lock() {
  # Locks rancios de Xvfb :95: se borran SOLO si el pid del lock está muerto.
  local lock=/tmp/.X95-lock pid
  [ -e "$lock" ] || return 0
  pid=$(grep -oE '[0-9]+' "$lock" | tail -1)
  if [ -n "$pid" ] && ! kill -0 "$pid" 2>/dev/null; then
    rm -f "$lock" /tmp/.X11-unix/X95
    say "borrado lock rancio de Xvfb :95 (pid $pid muerto)"
  fi
}

start_xvfb() {
  cleanup_stale_x_lock
  setsid Xvfb :95 -screen 0 1024x520x24 -nolisten tcp \
      >"$WORK/xvfb.log" 2>&1 </dev/null &
  echo "$!" > "$WORK/xvfb.pid"
  sleep 1.5
  local pid
  pid=$(cat "$WORK/xvfb.pid")
  kill -0 "$pid" 2>/dev/null \
    || { bad "Xvfb no arrancó: $(tail -3 "$WORK/xvfb.log")"; exit 1; }
}

list_windows() { python3 "$XD" windows 2>/dev/null | grep -oE '0x[0-9a-f]+' | sort; }

launch_client() { # launch_client <log> <args...> -> imprime el wid nuevo
  local log="$1"; shift
  local before after new
  before=$(list_windows)
  (cd "$PROJ" && exec "$J" -jar client/target/client.jar "$@") \
      >"$WORK/$log" 2>&1 </dev/null &
  echo "$!" > "$WORK/$log.pid"
  for _ in $(seq 1 80); do
    after=$(list_windows)
    new=$(comm -13 <(echo "$before") <(echo "$after") | tail -1)
    if [ -n "$new" ]; then echo "$new"; return 0; fi
    sleep 0.25
  done
  echo "FALLO: no apareció ventana de $log" >&2
  return 1
}

place() { python3 "$XD" place "$1" "$2" 36 >/dev/null; }
press() { python3 "$XD" key "$1" "$2" "${3:-80}" 1 >/dev/null; sleep 0.28; }
shot()  { import -window root "$CAP/$1"; }

start_bot() { # start_bot <letra> <quick|create> [jvm_args extra...]
  local letra="$1" accion="$2"; shift 2
  # shellcheck disable=SC2086
  (cd "$PROJ" && exec "$J" "$@" -cp "core/target/classes:$WORK" BotDod \
      localhost "$PORT" "$letra" "$accion") \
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
    if [ -n "$fm" ]; then bad "$desc: fallo en un bot: $fm"; return 1; fi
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

# ======================================================================
# 0. Jars, Xvfb y servidor
# ======================================================================
say "Preparando jars, sonda y Xvfb"
rm -f "$WORK"/bot*.log "$WORK"/bot*.log.pid "$WORK"/client-*.log "$WORK"/client-*.log.pid
[ -f "$PROJ/server/target/server.jar" ] && [ -f "$PROJ/client/target/client.jar" ] \
  || { bad "faltan jars: corre mvn -q package -DskipTests"; exit 1; }
[ -d "$PROJ/core/target/classes" ] || { bad "core/target/classes no existe: corre mvn verify"; exit 1; }
"$JAVAC" -cp "$PROJ/core/target/classes" -d "$WORK" "$DO/BotDod.java" \
  || { bad "compila BotDod"; exit 1; }

start_xvfb
ok "Xvfb :95 arriba (1024x520)"

"$J" -jar "$PROJ/server/target/server.jar" --port "$PORT" \
    >"$WORK/server.log" 2>&1 </dev/null &
echo "$!" > "$WORK/server.log.pid"
for _ in $(seq 1 40); do
  grep -q "Listo para conexiones" "$WORK/server.log" 2>/dev/null && break
  sleep 0.25
done
grep -q "Listo para conexiones" "$WORK/server.log" \
  || { bad "el servidor no arrancó: $(tail -3 "$WORK/server.log")"; exit 1; }
ok "Servidor en el puerto $PORT"

# ======================================================================
# 1. Bots y Ana en la misma sala
# ======================================================================
say "Bot A crea la sala con barrels+guardVariety; Bot B la encuentra (QuickPlay)"
start_bot A create -Dbot.barrels=true -Dbot.gvar=true -Dbot.barrelplay=true
wait_bot A '^SALA code=' 30 "A creó la sala" || exit 1
CODE=$(sala_code A)
[ -n "$CODE" ] || { bad "A no reportó sala"; exit 1; }
grep -qE '^OPCIONES big=false dash=false barrels=true gvar=true' "$WORK/botA.log" \
  && ok "A mandó SetMatchOptions con barrels+guardVariety" \
  || { bad "A no mandó las opciones F9"; exit 1; }
start_bot B quick -Dbot.barrelplay=true
wait_bot B '^SALA code=' 30 "B entró por QuickPlay" || exit 1
if [ "$CODE" = "$(sala_code B)" ]; then
  ok "A y B en la sala $CODE"
else
  bad "QuickPlay no agrupó a B con A (B=$(sala_code B))"; exit 1
fi

say "Ana: cliente online en Xvfb → menú de salas → QuickPlay → lista"
AWIN=$(launch_client "client-Ana.log" --mode online --host localhost --port "$PORT" --name Ana) || exit 1
place "$AWIN" 0
sleep 2.5
press "$AWIN" enter   # QuickPlay → 3ª plaza de la sala de A
sleep 2.5
press "$AWIN" r       # lista: con las 3 plazas llenas y listas arranca
wait_bot A '^MATCHSTART' 90 "la partida de $CODE empezó" || exit 1
grep -q "sala $CODE: partida empezó con 3 jugadores" "$WORK/server.log" \
  && ok "Check 0: la sala $CODE empezó con 3 jugadores (A, B y Ana)" \
  || bad "El servidor no reporta 3 jugadores: $(grep -E "sala $CODE" "$WORK/server.log" | head -2)"

# ======================================================================
# 2. Captura de inicio: barriles en el grid (mejor esfuerzo)
# ======================================================================
sleep 3
shot "graph-01-inicio.png"
N_BAR=$(python3 "$SCAN" "$CAP/graph-01-inicio.png" barrel)
say "Captura de inicio: $N_BAR px de barril en la vista de Ana (mejor esfuerzo)"
if [ "${N_BAR:-0}" -gt 0 ]; then
  ok "Check 2 (M6): $N_BAR píxeles BARREL en pantalla — el barril se pinta en el grid real"
else
  warn "Check 2 (M6): 0 px de barril en la vista inicial de Ana (los barriles pueden quedar fuera de su spawn; el grid los lleva — verificado por run-fase9.sh y WorldBarrelTest)"
fi

# ======================================================================
# 3. El sabueso (t≈185) y capturas de seguimiento (mejor esfuerzo)
# ======================================================================
say "Esperando el sabueso (marca SABUESO del bot A, t≈185 s)"
if wait_bot A '^SABUESO ' 230 "el sabueso apareció"; then
  ok "Check 3a: el sabueso está en el snapshot (SABUESO en el log de A)"
  N_SAB_MAX=0
  for i in 1 2 3; do
    sleep 2
    shot "graph-0$((i + 1))-sabueso.png"
    N=$(python3 "$SCAN" "$CAP/graph-0$((i + 1))-sabueso.png" sabueso)
    say "  captura graph-0$((i + 1)): $N px de sabueso"
    [ "${N:-0}" -gt "$N_SAB_MAX" ] && N_SAB_MAX=$N
    [ "$i" -lt 3 ] && sleep 18
  done
  if [ "$N_SAB_MAX" -gt 0 ]; then
    ok "Check 3b (M7): $N_SAB_MAX píxeles SABUESO en alguna captura — el sabueso se pinta violeta en la pantalla real"
  else
    warn "Check 3b (M7): 0 px de sabueso en las 3 capturas (el sabueso patrulla lejos del spawn de Ana; el kind viaja en el snapshot — verificado por run-fase9.sh y SabuesoTest)"
  fi
else
  bad "Check 3: sin SABUESO en 230 s — la partida graphical no llegó al sabueso"
fi

# ======================================================================
# 4. No regresión: cliente y servidor vivos y limpios
# ======================================================================
APID=$(cat "$WORK/client-Ana.log.pid" 2>/dev/null)
if [ -n "$APID" ] && kill -0 "$APID" 2>/dev/null; then
  ok "Check 4a: el cliente de Ana sigue vivo tras ~200 s de partida"
else
  bad "Check 4a: el cliente de Ana cayó"
fi
if grep -qE "Exception|SEVERE" "$WORK/client-Ana.log" 2>/dev/null; then
  bad "Check 4b: el cliente registró excepciones: $(grep -E 'Exception|SEVERE' "$WORK/client-Ana.log" | head -2 | tr '\n' ' ')"
else
  ok "Check 4b: el cliente sin excepciones en ~200 s renderizando barriles, cámaras y sabueso"
fi
if grep -q "SEVERE" "$WORK/server.log" 2>/dev/null; then
  bad "Check 4c: el servidor registró SEVERE"
else
  ok "Check 4c: el servidor sin SEVERE"
fi
FM=$(fail_marks)
[ -n "$FM" ] && bad "Check 4d: fallo en algún bot: $FM" || ok "Check 4d: los bots sin fallo"

N_BOOM=$(grep -c '^EV BARREL_EXPLODED ' "$WORK/botA.log" 2>/dev/null)
say "Resumen: ${N_BOOM:-0} detonaciones vistas por A; px barril=$N_BAR; px sabueso máx=$N_SAB_MAX"
if [ "$FAIL" -eq 0 ]; then
  ok "run-graphical: PASS"
else
  bad "run-graphical: hay checks en rojo (ver FALLA arriba)"
fi
exit "$FAIL"