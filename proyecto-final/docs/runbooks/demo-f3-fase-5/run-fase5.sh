#!/usr/bin/env bash
# Recorrido vivo del DoD de F3 fase 5 (PROMPT-F3 §Fase 5):
# «victoria de Extracción: cuenta final, robo y MatchEnd con stats visibles».
#
# Escenario: modo ONLINE con 3 jugadores en la sala única (Room.SLOTS=3;
# allReady exige las 3 plazas listas):
#   Ana  — cliente gráfico (Xvfb :95, ventana 768x448 en x=0, y=36),
#          espectadora ociosa: no recolecta nada, solo observa.
#   Bot1/Bot2 — BotFase5 headless por socket real (mismo protocolo que el
#          cliente): BFS sobre la cuadrícula del MatchStart, recogen
#          cristales del Núcleo y depositan en su Zona de Escape hasta
#          CRYSTALS_TO_WIN=10, disparando a los guardias que encuentran.
#
# Por qué bots headless: la Extracción competitiva necesita 3 jugadores
# reales; los bots juegan por el protocolo de producción (Hello→sala→
# ReadyToggle→MatchStart→MoveIntent/Snapshot) e imprimen marcas que este
# script lee. El servidor manda (regla 1 de AGENTS.md): la cuenta, el robo
# y el MatchEnd los decide el servidor; el bot solo lo reproduce.
#
# Los guardias sí spawnean (modo online, decisión de fase 3): el SHOOTER
# va a 4.5 celdas/s (más que la persecución 4.0 del guardia) y dispara a
# los que tiene a ≤4.5 celdas; una muerte cuesta ~5 s de respawn y los
# depósitos no se pierden, así que la carrera termina holgadamente dentro
# de MATCH_SECONDS=480.
#
# Cadena de verificación:
#   0. La partida empieza con 3 jugadores (log del servidor + MATCHSTART
#      de los bots): RF-21 sobre sockets reales, no solo en tests.
#   1. Basamento: antes de la cuenta no hay GLOW en la franja del banner
#      (centro-arriba de la ventana de Ana).
#   2. Cuenta final: al depositar 10 el servidor emite COUNTDOWN_STARTED;
#      Ana muestra el banner «¡NOMBRE debe conservar! N…» (RF-22).
#   3. MatchEnd: pantalla de ganador con overlay negro 0.75 (la media de
#      brillo cae a la mitad), título GLOW y stats por jugador en WHITE
#      (bajas + cristales) y semilla (RF-21). El ganador lo confirma el
#      log del bot (id del MatchEnd).
#   4. Dismiss: ENTER vuelve al lobby («CRYSTAL HEIST» en WHITE arriba-
#      izquierda; GAME_OVER es pegajoso hasta entonces) y el log del
#      servidor confirma «partida terminó, vuelve el lobby».
#
# El crédito de bajas entre jugadores (lastAttackerId/killCount) no se
# verifica aquí: los bots no se disparan entre sí y los guardias no
# cuentan (attacker −1). Está cubierto por WorldKillCreditTest (5 casos)
# y MatchSessionTest (stats del MatchEnd).
#
# Pré-requisito: `mvn -q package` (server.jar y client.jar) antes de
# correrlo. Uso: bash docs/runbooks/demo-f3-fase-5/run-fase5.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
F2="$HERE/../demo-f2-fase-5"
WORK="${FASE5_WORK:-$HOME/.local/share/crystalheist/f3-fase-5}"
CAP="$HERE/capturas"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
XD="$F2/xd.py"
SCAN="$HERE/scan_fase5.py"
PORT=5555
export DISPLAY=:95
mkdir -p "$WORK" "$CAP"
FAIL=0
trap stop_all EXIT

# Colores (GameView.Palette): GLOW del banner/título y stats, WHITE del
# título del lobby.
GLOW=a8f3ff
WHITE=e8f4ff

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

start_xvfb() {
  setsid Xvfb :95 -screen 0 1024x520x24 -nolisten tcp \
      >"$WORK/xvfb.log" 2>&1 </dev/null &
  echo "$!" > "$WORK/xvfb.pid"
  sleep 1.5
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
shot() { import -window root "$CAP/$1"; }
# cnt <png> <hex> <tol> <x0> <y0> <x1> <y1> — coords relativas a la ventana.
cnt() { python3 "$SCAN" count "$CAP/$1" 0 36 "$2" "$3" "$4" "$5" "$6" "$7"; }
mean() { python3 "$SCAN" mean "$CAP/$1" 0 36 "$2" "$3" "$4" "$5"; }

# wait_grep <regex> <timeout_s> <descripción>: espera una marca en los logs
# de los bots; si un bot sale antes de tiempo (TIMEOUT_BOT/READER_END/
# SIN_MATCHEND) o el servidor reporta un fallo interno (SEVERE: la corrida
# 1 congeló la sala con un ArrayIndexOutOfBoundsException y los bots
# quedaron con snapshots obsoletos sin marca propia), falla sin gastar el
# timeout completo.
wait_grep() {
  local re="$1" t="$2" desc="$3"
  local end=$((SECONDS + t)) i=0
  while [ "$SECONDS" -lt "$end" ]; do
    if grep -qE "$re" "$WORK"/bot*.log 2>/dev/null; then return 0; fi
    if grep -qE "TIMEOUT_BOT|READER_END|SIN_MATCHEND" "$WORK"/bot*.log 2>/dev/null; then
      bad "$desc: un bot salió antes: $(grep -hE 'TIMEOUT_BOT|READER_END|SIN_MATCHEND' "$WORK"/bot*.log | head -1)"
      return 1
    fi
    if grep -q "SEVERE" "$WORK/server.log" 2>/dev/null; then
      bad "$desc: el servidor cayó: $(grep -A1 'SEVERE' "$WORK/server.log" | head -2 | tr '\n' ' ')"
      return 1
    fi
    i=$((i + 1))
    if [ $((i % 15)) -eq 0 ]; then
      say "  … esperando $desc (último latido: $(grep -h '^HB' "$WORK"/bot*.log 2>/dev/null | tail -1))"
    fi
    sleep 2
  done
  bad "$desc: timeout tras ${t}s"
  return 1
}

# ======================================================================
# 0. Jars, sonda y servidor
# ======================================================================
say "Preparando jars y compilando la sonda BotFase5"
[ -f "$PROJ/server/target/server.jar" ] && [ -f "$PROJ/client/target/client.jar" ] \
  || { bad "faltan jars: corre mvn -q package antes"; exit 1; }
[ -d "$PROJ/core/target/classes" ] || { bad "core/target/classes no existe: corre mvn verify"; exit 1; }
"$JAVAC" -cp "$PROJ/core/target/classes" -d "$WORK" "$HERE/BotFase5.java" \
  || { bad "compila BotFase5"; exit 1; }

start_xvfb

"$J" -jar "$PROJ/server/target/server.jar" --port "$PORT" \
    >"$WORK/server.log" 2>&1 </dev/null &
echo "$!" > "$WORK/server.log.pid"
for _ in $(seq 1 40); do
  grep -q "Listo para conexiones" "$WORK/server.log" 2>/dev/null && break
  sleep 0.25
done
grep -q "Listo para conexiones" "$WORK/server.log" 2>/dev/null \
  && ok "servidor listo en :$PORT (clave vacía, como el default del cliente)" \
  || { bad "el servidor no arrancó: $(tail -3 "$WORK/server.log")"; exit 1; }

# ======================================================================
# 1. Ana: espectadora lista en el lobby
# ======================================================================
say "Ana: cliente online en Xvfb (espectadora; R = listo)"
A=$(launch_client "client-Ana.log" --mode online --host localhost --port "$PORT" --name Ana) || exit 1
place "$A" 0
sleep 2.5
# R marca lista a Ana. La cuenta no arranca hasta que las 3 plazas estén
# listas, así que pulsarla antes que los bots es seguro (y el toggle no
# se pisa: nadie más la des-lista).
press "$A" r

# ======================================================================
# 2. Bots: entran, eligen clase y se listan
# ======================================================================
say "Bots: Bot1 y Bot2 (headless, SHOOTER, mismo protocolo que el cliente)"
"$J" -cp "$PROJ/core/target/classes:$WORK" BotFase5 localhost "$PORT" Bot1 \
    >"$WORK/bot1.log" 2>&1 </dev/null &
echo "$!" > "$WORK/bot1.log.pid"
"$J" -cp "$PROJ/core/target/classes:$WORK" BotFase5 localhost "$PORT" Bot2 \
    >"$WORK/bot2.log" 2>&1 </dev/null &
echo "$!" > "$WORK/bot2.log.pid"

wait_grep "MATCHSTART" 45 "la partida no empezó (¿Ana quedó lista?)" || exit 1
grep -q "partida empezó con 3 jugadores" "$WORK/server.log" \
  && ok "Check 0: la partida empezó con 3 jugadores sobre sockets reales" \
  || bad "Check 0: el servidor no reporta 3 jugadores: $(grep -E 'partida' "$WORK/server.log" | head -2)"
BOT1_ID=$(grep -oE "^ID=[0-9]+" "$WORK/bot1.log" | head -1 | cut -d= -f2)
BOT2_ID=$(grep -oE "^ID=[0-9]+" "$WORK/bot2.log" | head -1 | cut -d= -f2)
say "ids de los bots: Bot1=$BOT1_ID Bot2=$BOT2_ID"

# ======================================================================
# 3. Basamento en partida
# ======================================================================
say "Basamento: la carrera dura ~2-4 min (1 cristal cada 6 s, tope 8)"
sleep 3
shot "00-partida.png"
M=$(mean "00-partida.png" 100 200 668 400)
n=$(cnt "00-partida.png" "$GLOW" 30 150 5 620 38)
[ "$n" -lt 60 ] \
  && ok "Check 1: sin banner antes de la cuenta (GLOW=$n px, media=$M)" \
  || bad "Check 1: hay GLOW en la franja del banner antes de la cuenta ($n px)"

# ======================================================================
# 4. Cuenta final → banner en Ana (RF-22)
# ======================================================================
say "Esperando COUNTDOWN (el primero en depositar 10 la declara)…"
wait_grep "COUNTDOWN leader=" 400 "nadie llegó a 10 cristales" || exit 1
LEADER_LINE=$(grep -hE "COUNTDOWN leader=" "$WORK"/bot*.log | head -1)
ok "Check 2a: cuenta final declarada por el servidor: $LEADER_LINE"
# El banner dura FINAL_COUNTDOWN_SECONDS=10 s; con 1 s de margen el
# restante aún se muestra cuando se dispara la captura.
sleep 1
shot "01-banner.png"
n=$(cnt "01-banner.png" "$GLOW" 30 150 5 620 38)
[ "$n" -gt 200 ] \
  && ok "Check 2b: banner «¡NOMBRE debe conservar!» visible en Ana (GLOW=$n px) — RF-22" \
  || bad "Check 2b: el banner no se ve en Ana (GLOW=$n px, esperaba >200)"

# ======================================================================
# 5. MatchEnd → pantalla de ganador con stats (RF-21)
# ======================================================================
say "Esperando MATCHEND (cuenta de 10 s + posible muerte súbita de 30 s)…"
wait_grep "MATCHEND winner=" 120 "el servidor no cerró el encuentro" || exit 1
END_LINE=$(grep -hE "MATCHEND winner=" "$WORK"/bot*.log | head -1)
WINNER=$(echo "$END_LINE" | grep -oE "winner=[-0-9]+" | cut -d= -f2)
if [ "$WINNER" = "-1" ]; then
  warn "empate persistente (NO_WINNER): la pantalla muestra «¡EMPATE!» — $END_LINE"
elif [ "$WINNER" = "$BOT1_ID" ] || [ "$WINNER" = "$BOT2_ID" ]; then
  ok "Check 3a: ganó un bot y el MatchEnd trae stats: $END_LINE"
else
  bad "Check 3a: ganó un id inesperado (¿Ana?): $END_LINE"
fi
sleep 1.5
shot "02-ganador.png"
M2=$(mean "02-ganador.png" 100 200 668 400)
awk -v a="$M2" -v b="$M" 'BEGIN{exit !(a < b * 0.5)}' \
  && ok "Check 3b: el overlay oscurece la pantalla (media $M → $M2)" \
  || bad "Check 3b: sin overlay de ganador (media $M → $M2)"
n=$(cnt "02-ganador.png" "$GLOW" 30 150 45 620 80)
[ "$n" -gt 100 ] \
  && ok "Check 3c: título del ganador en GLOW ($n px)" \
  || bad "Check 3c: sin título GLOW en la pantalla de ganador ($n px)"
n=$(cnt "02-ganador.png" "$WHITE" 25 30 95 420 250)
[ "$n" -gt 100 ] \
  && ok "Check 3d: stats por jugador (bajas + cristales) en WHITE ($n px) — RF-21" \
  || bad "Check 3d: sin stats WHITE ($n px, esperaba >100)"

# ======================================================================
# 6. Dismiss → lobby (GAME_OVER es pegajoso hasta dismissGameOver)
# ======================================================================
say "Dismiss: ENTER vuelve al lobby"
# Región calibrada contra la captura de referencia del lobby (fase 2,
# 06-host-lobby-3.png — píxel a píxel idéntica): «CRYSTAL HEIST» se
# renderiza en las filas 27-36 de la ventana y aporta ~112 px WHITE a
# tolerancia 25 (el antialiasing sobre el fondo oscuro consume el resto).
# La pantalla de ganador no tiene nada en esa esquina (medido: 0 px).
n_before=$(cnt "02-ganador.png" "$WHITE" 25 0 20 150 44)
press "$A" enter
sleep 1.5
shot "03-lobby.png"
n=$(cnt "03-lobby.png" "$WHITE" 25 0 20 150 44)
[ "$n" -gt 80 ] && [ "$n_before" -lt 20 ] \
  && ok "Check 4: de vuelta al lobby («CRYSTAL HEIST» WHITE=$n px; en ganador eran $n_before)" \
  || bad "Check 4: el dismiss no volvió al lobby (WHITE: ganador=$n_before, ahora=$n)"
grep -q "partida terminó, vuelve el lobby" "$WORK/server.log" \
  && ok "Check 5: el servidor cerró el encuentro y reabrió la sala" \
  || bad "Check 5: el servidor no reporta el fin de la partida"

say "Recorrido terminado. Capturas en $CAP"
[ "$FAIL" = "0" ] && ok "DoD fase 5 verificado en vivo" || bad "hay checks fallidos"
exit "$FAIL"