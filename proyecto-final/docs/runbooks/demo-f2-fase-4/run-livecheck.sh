#!/usr/bin/env bash
# Verificación en vivo de la fase 4 (mapas procedurales): corre una partida
# por cada estilo (LABERINTO, ABIERTO, CRUCES). En cada una:
#   1. levanta servidor + 3 clientes en Xvfb :95 (stack.sh),
#   2. el anfitrión cambia el estilo con M hasta el estilo pedido,
#   3. captura el lobby y hace OCR de las 3 ventanas (Mapa/Modo + Semilla),
#   4. los 3 marcan listo y se captura la partida,
#   5. genera con GenMap la cuadrícula esperada para (semilla, estilo) del
#      log del servidor y hace pixel scan de las 3 ventanas (verify_map.py).
# Uso: bash docs/runbooks/demo-f2-fase-4/run-livecheck.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
WORK="${LIVECHECK_WORK:-$HOME/.local/share/crystalheist/livecheck-f4}"
CAP="$HERE/capturas"
JAVA_BIN="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC_BIN="$(dirname "$JAVA_BIN")/javac"
export LIVECHECK_WORK="$WORK"
export DISPLAY=:95
mkdir -p "$WORK" "$CAP"

"$JAVAC_BIN" -cp "$PROJ/core/target/classes" -d "$WORK" "$HERE/GenMap.java" || exit 1

crop_ocr() {
  local png="$1" style="$2"
  python3 - "$png" "$WORK" "$style" <<'PY'
import sys
from PIL import Image, ImageOps
png, work, style = sys.argv[1], sys.argv[2], sys.argv[3]
im = Image.open(png)
for name, x in (("A", 0), ("L", 768), ("S", 1536)):
    c = im.crop((x, 36 + 55, x + 560, 36 + 105)).convert("L")
    c = ImageOps.autocontrast(c)
    c.resize((560 * 4, 50 * 4), Image.LANCZOS).save(f"{work}/lobby-{style}-{name}.png")
PY
  for n in A L S; do
    tesseract "$WORK/lobby-$style-$n.png" "$WORK/lobby-$style-$n" -l spa+eng --psm 6 2>/dev/null
  done
}

run_style() {
  local style="$1" presses="$2"
  echo "=========== $style ==========="
  bash "$HERE/stack.sh" > "$WORK/stack-$style.log" 2>&1 || {
    echo "FALLO stack.sh"; cat "$WORK/stack-$style.log"; exit 1; }
  local A L S
  read -r A L S < <(sed -nE 's/^A=([^ ]+) L=([^ ]+) S=([^ ]+).*/\1 \2 \3/p' "$WORK/windows.txt")
  if [ -z "${A:-}" ]; then echo "sin windows.txt"; exit 1; fi
  for i in $(seq 1 "$presses"); do
    python3 "$HERE/xd.py" key "$A" m 120 1
    sleep 0.5
  done
  sleep 1.0
  import -window root "$CAP/lobby-$style.png"
  crop_ocr "$CAP/lobby-$style.png" "$style"
  echo "--- OCR lobby ($style) ---"
  for n in A L S; do
    echo "[$n] $(tr '\n' ' ' < "$WORK/lobby-$style-$n.txt")"
  done

  python3 "$HERE/xd.py" key "$A" r 100 1
  sleep 0.4
  python3 "$HERE/xd.py" key "$L" r 100 1
  sleep 0.4
  python3 "$HERE/xd.py" key "$S" r 100 1
  sleep 4.6
  import -window root "$CAP/match-$style.png"

  local line seed
  line=$(grep "partida empezó" "$WORK/server.log" | tail -1)
  seed=$(echo "$line" | sed -nE 's/.*semilla ([0-9]+).*/\1/p')
  echo "log: $line"
  if [ -z "$seed" ]; then echo "no se encontró la semilla en server.log"; exit 1; fi
  "$JAVA_BIN" -cp "$PROJ/core/target/classes:$WORK" GenMap "$seed" "$style" > "$CAP/map-$style.txt"
  head -1 "$CAP/map-$style.txt"
  tail -n +2 "$CAP/map-$style.txt" > "$WORK/grid-$style.txt"
  python3 "$HERE/verify_map.py" "$CAP/match-$style.png" "$WORK/grid-$style.txt" \
      | tee "$WORK/verify-$style.txt"
  echo "seed=$seed" > "$WORK/seed-$style.txt"
}

run_style LABERINTO 0
run_style ABIERTO 1
run_style CRUCES 2

# limpiar el stack al terminar
pkill -9 -f "java -jar client/target/client.jar" 2>/dev/null
pkill -9 -f "java -jar server/target/server.jar" 2>/dev/null
pkill -9 -f "Xvfb :95" 2>/dev/null
echo "listo"
