#!/usr/bin/env bash
# Levanta Xvfb :95 + 1 servidor + 3 clientes (Ana, Luis, Sofi) de Crystal Heist.
# Uso: bash docs/runbooks/demo-f2-fase-3/stack.sh
# Artefactos (logs, pids, capturas): $LIVECHECK_WORK o ~/.local/share/crystalheist/livecheck
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
WORK="${LIVECHECK_WORK:-$HOME/.local/share/crystalheist/livecheck}"
mkdir -p "$WORK"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
PROJ="$(cd "$HERE/../../.." && pwd)"
PORT="${PORT:-5555}"
export DISPLAY=:95
cd "$WORK"

# --- limpiar ---
# Solo procesos java/Xvfb: el patrón no debe coincidir con la shell que
# invoca este script (p. ej. si su línea de comandos menciona los jars).
pkill -9 -f "java -jar client/target/client.jar" 2>/dev/null
pkill -9 -f "java -jar server/target/server.jar" 2>/dev/null
pkill -9 -f "Xvfb :95" 2>/dev/null
sleep 1
rm -f server.log client-*.log windows.txt
echo "limpiado"

# --- Xvfb (setsid: sobrevive a que la shell que lanzó el script termine) ---
setsid Xvfb :95 -screen 0 2400x520x24 -nolisten tcp >"$WORK/xvfb.log" 2>&1 < /dev/null &
sleep 1.5

# --- servidor ---
(cd "$PROJ" && exec setsid "$J" -jar server/target/server.jar --port $PORT) > "$WORK/server.log" 2>&1 < /dev/null &
sleep 0.6
pgrep -n -f "java -jar server/target/server.jar --port $PORT" > "$WORK/server.pid"
for i in $(seq 1 40); do
  if ss -ltn 2>/dev/null | grep -q ":$PORT "; then break; fi
  sleep 0.25
done
echo "server pid=$(cat "$WORK/server.pid") puerto=$(ss -ltn 2>/dev/null | grep -c ":$PORT ")"

# --- clientes ---
list_windows() { python3 "$HERE/xd.py" windows 2>/dev/null | grep -oE '0x[0-9a-f]+' | sort; }

launch() {
  local name="$1"
  (cd "$PROJ" && exec setsid "$J" -jar client/target/client.jar --mode online \
      --host localhost --port $PORT --name "$name") \
      > "$WORK/client-$name.log" 2>&1 < /dev/null &
}

wait_new_window() {
  local before="$1" tries="$2" after
  for i in $(seq 1 $tries); do
    after=$(list_windows)
    if [ "$after" != "$before" ]; then
      comm -13 <(echo "$before") <(echo "$after") | tail -1
      return 0
    fi
    sleep 0.5
  done
  return 1
}

before=$(list_windows)
launch Ana
A=$(wait_new_window "$before" 60) || { echo "FALLO ventana Ana"; cat "$WORK/client-Ana.log"; exit 1; }
pgrep -n -f "client.jar .*--name Ana" > "$WORK/client-Ana.pid"
sleep 1.5
before=$(list_windows)
launch Luis
L=$(wait_new_window "$before" 60) || { echo "FALLO ventana Luis"; cat "$WORK/client-Luis.log"; exit 1; }
pgrep -n -f "client.jar .*--name Luis" > "$WORK/client-Luis.pid"
sleep 1.5
before=$(list_windows)
launch Sofi
S=$(wait_new_window "$before" 60) || { echo "FALLO ventana Sofi"; cat "$WORK/client-Sofi.log"; exit 1; }
pgrep -n -f "client.jar .*--name Sofi" > "$WORK/client-Sofi.pid"
sleep 2

echo "A=$A L=$L S=$S" | tee "$WORK/windows.txt"
# Las tres ventanas lado a lado (768x448 cada una sobre root 2400x520).
python3 "$HERE/xd.py" place "$A" 0 36
python3 "$HERE/xd.py" place "$L" 768 36
python3 "$HERE/xd.py" place "$S" 1536 36
echo "ventanas:"
python3 "$HERE/xd.py" windows
echo "pids: server=$(cat "$WORK/server.pid") ana=$(cat "$WORK/client-Ana.pid") luis=$(cat "$WORK/client-Luis.pid") sofi=$(cat "$WORK/client-Sofi.pid")"
