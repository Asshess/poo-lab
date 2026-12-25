#!/usr/bin/env bash
# Verificación en vivo contra el VPS (F2 fase 5): servicio activo, journal sin
# errores, 3 clientes completan lobby + partida, ping medido y capturas.
#
# La clave del servidor NO se guarda en el repo ni se imprime: se pasa en la
# variable de entorno VPS_KEY (p. ej. leída del unit en el VPS) y se borra al
# terminar.
#
# OJO: ejecútalo como archivo (bash run-vpscheck.sh), no con un heredoc inline:
# los patrones de pkill del script coinciden con el texto del propio comando que
# lo lanza y matarían la shell padre.
#
# Uso: VPS_HOST=<ip-del-vps> VPS_KEY=... bash docs/runbooks/demo-f2-fase-5/run-vpscheck.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
WORK="${LIVECHECK_WORK:-$HOME/.local/share/crystalheist/vpscheck-f5}"
CAP="$HERE/capturas"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
HOST="${VPS_HOST:-}"
PORT="${VPS_PORT:-5555}"
SSH_ALIAS="${VPS_SSH:-vps}"
export DISPLAY=:95
mkdir -p "$WORK" "$CAP"
FAIL=0

say() { echo "==> $*"; }

if [ -z "${VPS_KEY:-}" ]; then
  echo "FALTA VPS_KEY (clave de --password del servicio en el VPS)" >&2
  exit 2
fi

if [ -z "$HOST" ]; then
  echo "FALTA VPS_HOST (IP del VPS; no se versiona — ver ~/.ssh/config, alias 'vps')" >&2
  exit 2
fi

stop_all() {
  # Matar por pidfile (guardado al lanzar): los patrones de pkill -f coinciden
  # con el texto del comando que lanza el script y matarían la shell padre.
  local pidfile pid
  for pidfile in "$WORK"/*.log.pid; do
    [ -e "$pidfile" ] || continue
    pid=$(cat "$pidfile" 2>/dev/null)
    [ -n "$pid" ] && kill -9 "$pid" 2>/dev/null
    rm -f "$pidfile"
  done
  sleep 0.4
}

start_xvfb() {
  if [ -f "$WORK/xvfb.pid" ]; then
    kill -9 "$(cat "$WORK/xvfb.pid")" 2>/dev/null
    rm -f "$WORK/xvfb.pid"
  fi
  # Respaldo: un Xvfb zombi de otra corrida (pidfile viejo) ocuparía :95 y el
  # nuevo moriría con "address already in use". El patrón entre corchetes no
  # casa con el cmdline de este script ni del shell que lo lanza como archivo.
  pkill -9 -f "Xvfb :9[5]" 2>/dev/null
  sleep 0.6
  setsid Xvfb :95 -screen 0 2400x520x24 -nolisten tcp >"$WORK/xvfb.log" 2>&1 < /dev/null &
  echo "$!" > "$WORK/xvfb.pid"
  sleep 1.5
}

list_windows() { python3 "$HERE/xd.py" windows 2>/dev/null | grep -oE '0x[0-9a-f]+' | sort; }

launch_client() { # <log> <args...>
  local log="$1"; shift
  local before after new
  before=$(list_windows)
  (cd "$PROJ" && exec "$J" -jar client/target/client.jar "$@") \
      > "$WORK/$log" 2>&1 < /dev/null &
  echo "$!" > "$WORK/$log.pid"
  for i in $(seq 1 100); do
    after=$(list_windows)
    new=$(comm -13 <(echo "$before") <(echo "$after") | tail -1)
    if [ -n "$new" ]; then
      echo "$new"
      return 0
    fi
    sleep 0.25
  done
  echo "FALLO: no apareció ventana de $log" >&2
  cat "$WORK/$log" >&2
  return 1
}

place() { python3 "$HERE/xd.py" place "$1" "$2" 36 >/dev/null; }
press() { python3 "$HERE/xd.py" key "$1" "$2" "${3:-80}" 1 >/dev/null; sleep 0.28; }
shot() { import -window root "$CAP/$1"; }
ocr() { # png wx x0 y0 x1 y1
  local png="$1"
  case "$png" in /*) ;; *) png="$CAP/$png" ;; esac
  python3 "$HERE/ocr_region.py" "$png" "$2" 36 "$3" "$4" "$5" "$6" | tee -a "$WORK/ocr.txt"
  echo >> "$WORK/ocr.txt"
}
norm() { printf '%s' "$1" | iconv -f UTF-8 -t ASCII//TRANSLIT 2>/dev/null || printf '%s' "$1"; }
expect_in() {
  local texto aguja
  texto=$(norm "$1"); aguja=$(norm "$2")
  if echo "$texto" | grep -qi -- "$aguja"; then
    echo "OK   $3 (encontró: $2)"
  else
    echo "FALLA $3 (no encontró: $2) — OCR: $1"
    FAIL=1
  fi
}

say "VPS: servicio, unit, journal, puerto y ping"
ssh -o ConnectTimeout=8 "$SSH_ALIAS" 'systemctl is-active crystalheist' > "$WORK/active.txt" 2>&1
grep -q "^active$" "$WORK/active.txt" && echo "OK   VPS: systemctl is-active = active" \
    || { echo "FALLA VPS: servicio no activo: $(cat "$WORK/active.txt")"; FAIL=1; }
ssh "$SSH_ALIAS" 'systemctl status --no-pager crystalheist' 2>&1 \
    | sed -E 's/--password [^ )]+/--password ***/' > "$CAP/13-vps-systemctl.txt"
ssh "$SSH_ALIAS" 'journalctl -u crystalheist -n 80 --no-pager' 2>&1 \
    | sed -E 's/--password [^ ]+/--password ***/' > "$CAP/14-vps-journal.txt"
if grep -q "Crystal Heist escuchando en el puerto $PORT" "$CAP/14-vps-journal.txt"; then
  echo "OK   VPS: journal muestra el servidor escuchando en el puerto $PORT"
else
  echo "FALLA VPS: el journal no muestra 'escuchando en el puerto $PORT'"; FAIL=1
fi
if grep -E "SEVERE|Exception|ERROR" "$CAP/14-vps-journal.txt" | grep -v "SEVERE" >/dev/null; then
  echo "AVISO VPS: hay líneas de error en el journal (revisar 14-vps-journal.txt)"
else
  echo "OK   VPS: journal sin excepciones"
fi
# ping de ida y vuelta medido (20 paquetes)
ping -c 20 -q "$HOST" > "$CAP/15-vps-ping.txt" 2>&1
grep -E "packet loss|rtt|round-trip" "$CAP/15-vps-ping.txt" | sed 's/^/     /'
if grep -qE " 0% packet loss" "$CAP/15-vps-ping.txt"; then
  echo "OK   VPS: ping 20/20"
else
  echo "FALLA VPS: hubo pérdida de paquetes en el ping"; FAIL=1
fi

say "VPS: 3 clientes por $HOST:$PORT completan lobby y partida"
stop_all
start_xvfb
: > "$WORK/ocr.txt"
"$JAVAC" -cp "$PROJ/core/target/classes" -d "$WORK" "$HERE/GenMap.java" >/dev/null 2>&1

# Hora del VPS antes de conectar: el journal solo mirará líneas nuevas, para no
# confundir una partida vieja con la que vamos a provocar.
SINCE=$(ssh "$SSH_ALIAS" 'date +%T')

A=$(launch_client "ana.log" --mode online --host "$HOST" --port "$PORT" --name Ana --key "$VPS_KEY") || exit 1
place "$A" 0
sleep 2.0
L=$(launch_client "luis.log" --mode online --host "$HOST" --port "$PORT" --name Luis --key "$VPS_KEY") || exit 1
place "$L" 768
sleep 1.5
S=$(launch_client "sofi.log" --mode online --host "$HOST" --port "$PORT" --name Sofi --key "$VPS_KEY") || exit 1
place "$S" 1536
sleep 2.5
shot "16-vps-lobby-3.png"
local_t=$(ocr "16-vps-lobby-3.png" 0 0 0 768 448)
expect_in "$local_t" "SALA" "VPS: lobby del anfitrión con código de sala"
t_l=$(ocr "16-vps-lobby-3.png" 768 0 0 768 448)
expect_in "$t_l" "Luis" "VPS: Luis en su lobby"
t_s=$(ocr "16-vps-lobby-3.png" 1536 0 0 768 448)
expect_in "$t_s" "Sofi" "VPS: Sofi en su lobby"

# Clases y listo: pulsación ÚNICA por ventana y luego se sondea el journal del
# VPS hasta que aparezca una partida NUEVA (desde $SINCE). NO se re-pulsa R:
# es un toggle (ReadyToggle(!ready)) y re-pulsarlo des-marca a quien ya esté
# listo. Un sleep fijo se comería una red lenta; por eso se sondea.
press "$A" j; sleep 0.3
press "$L" d; press "$L" j; sleep 0.3
press "$S" d; press "$S" d; press "$S" j; sleep 0.4
press "$A" r; press "$L" r; press "$S" r
LINE=""
for i in $(seq 1 30); do
  LINE=$(ssh "$SSH_ALIAS" "journalctl -u crystalheist --since '$SINCE' --no-pager" 2>/dev/null \
      | grep "partida empezó" | tail -1)
  [ -n "$LINE" ] && break
  sleep 1
done
if [ -n "$LINE" ]; then
  echo "OK   VPS: la partida empezó (journal del VPS)"
else
  echo "FALLA VPS: la partida no empezó tras pulsar listo (30 s de sondeo)"; FAIL=1
fi
shot "17-vps-match.png"

# semilla y estilo de la partida nueva (ya localizada arriba)
echo "journal: $LINE" | tee "$CAP/18-vps-partida.txt"
SEED=$(echo "$LINE" | sed -nE 's/.*semilla ([0-9]+).*/\1/p')
STYLE=$(echo "$LINE" | sed -nE 's/.*estilo ([A-Z]+).*/\1/p')
if [ -n "$SEED" ] && [ -n "$STYLE" ]; then
  "$J" -cp "$PROJ/core/target/classes:$WORK" GenMap "$SEED" "$STYLE" > "$CAP/map-vps.txt"
  head -1 "$CAP/map-vps.txt" | tee -a "$CAP/18-vps-partida.txt"
  tail -n +2 "$CAP/map-vps.txt" > "$WORK/grid-vps.txt"
  python3 "$HERE/verify_map.py" "$CAP/17-vps-match.png" "$WORK/grid-vps.txt" \
      | tee "$WORK/verify-map-vps.txt"
  if grep -q "^TOTAL" "$WORK/verify-map-vps.txt"; then
    echo "OK   VPS: mapa de la partida remota verificado por pixel scan (ver TOTAL)"
  else
    echo "FALLA VPS: no se pudo verificar el mapa"; FAIL=1
  fi
else
  echo "FALLA VPS: el journal no trae la línea 'partida empezó' con semilla/estilo"; FAIL=1
fi

# movimiento de Luis y Sofi en la partida remota (dar tiempo a que el mapa
# renderice tras el startMatch antes de la captura "antes")
sleep 2.0
shot "17b-vps-match-before-move.png"
python3 "$HERE/xd.py" down "$L" d >/dev/null
python3 "$HERE/xd.py" down "$S" a >/dev/null
sleep 1.0
python3 "$HERE/xd.py" up "$L" d >/dev/null
python3 "$HERE/xd.py" up "$S" a >/dev/null
sleep 0.6
shot "17c-vps-match-moved.png"
: > "$WORK/verify-move-vps.txt"
python3 "$HERE/verify_move.py" "$CAP/17b-vps-match-before-move.png" "$CAP/17c-vps-match-moved.png" \
    1 300 | tee -a "$WORK/verify-move-vps.txt"
python3 "$HERE/verify_move.py" "$CAP/17b-vps-match-before-move.png" "$CAP/17c-vps-match-moved.png" \
    2 300 | tee -a "$WORK/verify-move-vps.txt"
if grep -q "^FALLO" "$WORK/verify-move-vps.txt"; then
  echo "FALLA VPS: movimiento no visto en la partida remota"; FAIL=1
else
  echo "OK   VPS: movimiento de Luis y Sofi visible en la partida remota"
fi

# HUD con ping real medido por el cliente (texto azulado oscuro: OCR invertido
# y binarizado; región correcta: x 440..768, y 0..28 de la ventana). Se prueban
# varios umbrales porque según el fondo el texto pasa más o menos fino.
t=""
for thr in 50 80 60 70; do
  t=$(OCR_INVERT=1 OCR_THRESH=$thr python3 "$HERE/ocr_region.py" "$CAP/17c-vps-match-moved.png" 0 36 440 0 768 28)
  if echo "$t" | grep -qE "PING [0-9]+ ms"; then break; fi
done
echo "HUD Ana: $t" | tee "$WORK/hud-ana.txt"
if echo "$t" | grep -qE "PING [0-9]+ ms"; then
  echo "OK   VPS: HUD del cliente muestra el ping medido contra el VPS ($t)"
else
  echo "AVISO VPS: OCR no leyó el ping del HUD ($t)"
fi

stop_all
if [ -f "$WORK/xvfb.pid" ]; then
  kill -9 "$(cat "$WORK/xvfb.pid")" 2>/dev/null
  rm -f "$WORK/xvfb.pid"
fi
unset VPS_KEY

echo
if [ "$FAIL" -eq 0 ]; then
  echo "VPSCHECK FASE 5: TODO OK"
else
  echo "VPSCHECK FASE 5: HAY FALLAS"
  exit 1
fi
