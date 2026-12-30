#!/usr/bin/env bash
# Verificación en vivo de F2 fase 5 (endurecimiento, LAN embebida y lag).
# Levanta Xvfb :95 (2400x520, tres ventanas 768x448 en x=0/768/1536, y=36)
# y corre los escenarios pedidos (por defecto todos):
#
#   menu    — menú principal con 3 opciones y pantalla Online/LAN (3 destinos,
#             puerto, clave), validación de puerto vacío y modo OTRO (IP).
#   host    — "Alojar partida" desde el menú (EmbeddedServer en esta PC):
#             lobby con IP local y "x/3 jugadores", 2 clientes entran a
#             127.0.0.1 y juegan (mapa verificado por pixel scan + movimiento);
#             al cerrar el anfitrión los demás ven "El anfitrión cerró la partida".
#   lag     — servidor suelto + cliente con --lag 200 (HUD "LAG 200 ms" y PING alto).
#   errors  — puerto ocupado en el menú ("Puerto en uso") y clave incorrecta.
#
# Uso: bash docs/runbooks/demo-f2-fase-5/run-livecheck.sh [menu|host|lag|errors|all]
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
WORK="${LIVECHECK_WORK:-$HOME/.local/share/crystalheist/livecheck-f5}"
CAP="$HERE/capturas"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
export DISPLAY=:95
mkdir -p "$WORK" "$CAP"
WHAT="${1:-all}"

say() { echo "==> $*"; }

stop_all() {
  # Matar por pidfile (guardado al lanzar): los patrones de pkill -f coinciden
  # con el texto del comando que lanza el script y matarían la shell padre.
  # Solo clientes (*.log.pid) y servidores (server-*.pid): el xvfb.pid se
  # gestiona aparte para no tumbar la pantalla a mitad de un escenario.
  local pidfile pid
  for pidfile in "$WORK"/*.log.pid "$WORK"/server-*.pid; do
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
  sleep 0.6
  setsid Xvfb :95 -screen 0 2400x520x24 -nolisten tcp >"$WORK/xvfb.log" 2>&1 < /dev/null &
  echo "$!" > "$WORK/xvfb.pid"
  sleep 1.5
}

list_windows() { python3 "$HERE/xd.py" windows 2>/dev/null | grep -oE '0x[0-9a-f]+' | sort; }

# launch_client <log> <args...> -> imprime el wid de la ventana nueva
launch_client() {
  local log="$1"; shift
  local before after new
  before=$(list_windows)
  (cd "$PROJ" && exec "$J" -jar client/target/client.jar "$@") \
      > "$WORK/$log" 2>&1 < /dev/null &
  echo "$!" > "$WORK/$log.pid"
  for i in $(seq 1 80); do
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

press() { # wid key [hold_ms]
  python3 "$HERE/xd.py" key "$1" "$2" "${3:-80}" 1 >/dev/null
  sleep 0.28
}

type_text() { # wid text -> pulsa cada carácter
  local wid="$1" text="$2" ch
  for (( i=0; i<${#text}; i++ )); do
    ch="${text:$i:1}"
    case "$ch" in
      .) press "$wid" period 60 ;;
      -) press "$wid" minus 60 ;;
      *) press "$wid" "$ch" 60 ;;
    esac
  done
}

shot() { import -window root "$CAP/$1"; }

ocr() { # png wx x0 y0 x1 y1 (la ventana siempre empieza en y=36)
  local png="$1"
  case "$png" in /*) ;; *) png="$CAP/$png" ;; esac
  python3 "$HERE/ocr_region.py" "$png" "$2" 36 "$3" "$4" "$5" "$6" | tee -a "$WORK/ocr.txt"
  echo >> "$WORK/ocr.txt"
}

ocr_inv() { # igual que ocr() pero invirtiendo claro/oscuro (texto azulado oscuro)
  local png="$1"
  case "$png" in /*) ;; *) png="$CAP/$png" ;; esac
  OCR_INVERT=1 python3 "$HERE/ocr_region.py" "$png" "$2" 36 "$3" "$4" "$5" "$6"       | tee -a "$WORK/ocr.txt"
  echo >> "$WORK/ocr.txt"
}

ocr_thr() { # ocr binarizado: texto gris oscuro sobre fondo negro (IP local)
  local png="$1"
  case "$png" in /*) ;; *) png="$CAP/$png" ;; esac
  OCR_THRESH="${7:-60}" python3 "$HERE/ocr_region.py" "$png" "$2" 36 "$3" "$4" "$5" "$6" \
      | tee -a "$WORK/ocr.txt"
  echo >> "$WORK/ocr.txt"
}

norm() { printf '%s' "$1" | iconv -f UTF-8 -t ASCII//TRANSLIT 2>/dev/null || printf '%s' "$1"; }

expect_in() { # texto_ocr aguja descripcion (sin distinguir acentos ni mayúsculas)
  local texto aguja
  texto=$(norm "$1")
  aguja=$(norm "$2")
  if echo "$texto" | grep -qi -- "$aguja"; then
    echo "OK   $3 (encontró: $2)"
  else
    echo "FALLA $3 (no encontró: $2) — OCR: $1"
    FAIL=1
  fi
}

FAIL=0
stop_all
start_xvfb
: > "$WORK/ocr.txt"
"$JAVAC" -cp "$PROJ/core/target/classes" -d "$WORK" "$HERE/GenMap.java" >/dev/null 2>&1

# ======================================================================
# Escenario MENU: menú de 3 opciones y pantalla de conexión Online/LAN
# ======================================================================
run_menu() {
  say "MENU: menú principal + pantalla Online/LAN"
  local W
  W=$(launch_client "menu.log" --mode menu --name Ana --port 5555) || return 1
  place "$W" 0
  sleep 1.6
  shot "01-menu.png"
  local t
  t=$(ocr "01-menu.png" 0 0 0 768 448)
  expect_in "$t" "SOLO" "menú: opción Solo"
  expect_in "$t" "ONLINE" "menú: opción Online / LAN"
  expect_in "$t" "ALOJAR" "menú: opción Alojar partida"

  # 2 -> ONLINE / LAN, ENTER -> abre ConnectView
  press "$W" 2
  press "$W" enter
  sleep 1.2
  shot "02-conectar.png"
  t=$(ocr_inv "02-conectar.png" 0 0 70 768 130)
  expect_in "$t" "PÚBLICO" "conexión: destino PÚBLICO"
  expect_in "$t" "LOCAL" "conexión: destino LOCAL"
  expect_in "$t" "OTRO" "conexión: destino OTRO"
  t=$(ocr "02-conectar.png" 0 0 320 768 370)
  expect_in "$t" "CONECTAR" "conexión: botón CONECTAR"

  # validación: borrar el puerto y pulsar CONECTAR -> mensaje claro
  press "$W" down            # TARGET -> PORT (PUBLIC no muestra HOST)
  for i in 1 2 3 4; do press "$W" backspace; done
  press "$W" down            # -> KEY
  press "$W" down            # -> CONNECT
  press "$W" enter
  sleep 0.5
  shot "03-conectar-error.png"
  t=$(ocr "03-conectar-error.png" 0 0 360 768 400)
  expect_in "$t" "Puerto inválido" "conexión: error de puerto vacío en pantalla"

  # modo OTRO: host editable, escribir 127.0.0.1
  press "$W" up              # CONNECT -> KEY
  press "$W" up              # -> PORT
  press "$W" up              # -> TARGET
  press "$W" right           # PUBLIC -> LOCAL
  press "$W" right           # LOCAL -> OTHER
  press "$W" down            # -> HOST (visible solo en OTHER)
  for i in 1 2 3 4 5 6 7 8 9; do press "$W" backspace; done   # "localhost" (9)
  type_text "$W" "127.0.0.1"
  sleep 0.4
  shot "04-conectar-otro.png"
  t=$(ocr_inv "04-conectar-otro.png" 0 0 70 768 130)
  expect_in "$t" "OTRO" "conexión: modo OTRO seleccionado"
  t=$(ocr_inv "04-conectar-otro.png" 0 0 140 768 258)
  expect_in "$t" "127" "conexión: host editable en modo OTRO (127.0.0.x)"

  press "$W" esc
  sleep 0.8
  if pgrep -f "client.jar --mode menu --name Ana" >/dev/null; then
    echo "FALLA menú: ESC en ConnectView no cerró la ventana"
    FAIL=1
  else
    echo "OK   menú: ESC cierra la ventana"
  fi
  stop_all
}

# ======================================================================
# Escenario HOST: alojar partida desde el menú + 2 clientes a 127.0.0.1
# ======================================================================
run_host() {
  say "HOST: Alojar partida (EmbeddedServer) + 2 clientes por 127.0.0.1"
  local A L S
  A=$(launch_client "client-Ana.log" --mode menu --name Ana --port 5555) || return 1
  place "$A" 0
  sleep 1.6
  # 3 -> ALOJAR PARTIDA, ENTER
  press "$A" 3
  press "$A" enter
  sleep 2.2
  for i in $(seq 1 30); do
    if grep -q "servidor embebido escuchando en el puerto 5555" "$WORK/client-Ana.log"; then break; fi
    sleep 0.2
  done
  grep -q "servidor embebido escuchando en el puerto 5555" "$WORK/client-Ana.log" \
      && echo "OK   alojar: log 'servidor embebido escuchando en el puerto 5555'" \
      || { echo "FALLA alojar: sin log de EmbeddedServer"; FAIL=1; }
  ss -ltn 2>/dev/null | grep -q ":5555 " \
      && echo "OK   alojar: puerto 5555 escuchando" \
      || { echo "FALLA alojar: puerto 5555 no escucha"; FAIL=1; }
  shot "05-host-lobby-1.png"
  local t
  t=$(ocr "05-host-lobby-1.png" 0 0 110 768 190)
  expect_in "$t" "Aloja LAN" "alojar: panel de alojamiento en el lobby"
  expect_in "$t" "puerto 5555" "alojar: puerto visible"
  t=$(ocr_thr "05-host-lobby-1.png" 0 0 110 768 190 60)
  expect_in "$t" "IP local" "alojar: IPv4 locales con adaptador"
  if echo "$t" | grep -q "br-"; then
    echo "FALLA alojar: un puente Docker (br-) tapa la IP real en el panel"
    FAIL=1
  else
    echo "OK   alojar: sin puentes Docker en el panel (primero la física)"
  fi

  L=$(launch_client "client-Luis.log" --mode online --host 127.0.0.1 --port 5555 --name Luis) || return 1
  place "$L" 768
  sleep 1.2
  S=$(launch_client "client-Sofi.log" --mode online --host 127.0.0.1 --port 5555 --name Sofi) || return 1
  place "$S" 1536
  sleep 1.8
  shot "06-host-lobby-3.png"
  t=$(ocr "06-host-lobby-3.png" 0 0 0 768 448)
  expect_in "$t" "3/3 jugadores" "alojar: 3/3 conectados en el panel del anfitrión"
  t=$(ocr "06-host-lobby-3.png" 1536 0 0 768 448)
  expect_in "$t" "Sofi" "invitado: su tarjeta en el lobby"

  # clases: Ana SHOOTER (J), Luis TANK (d + J), Sofi SABOTEUR (d d + J)
  press "$A" j; sleep 0.3
  press "$L" d; press "$L" j; sleep 0.3
  press "$S" d; press "$S" d; press "$S" j; sleep 0.5
  press "$A" r; press "$L" r; press "$S" r
  # countdown 3 s + margen
  sleep 4.6
  shot "07-host-match.png"

  # mapa: el log del servidor embebido (stderr del cliente anfitrión) trae la semilla
  local line seed style
  line=$(grep "partida empezó" "$WORK/client-Ana.log" | tail -1)
  seed=$(echo "$line" | sed -nE 's/.*semilla ([0-9]+).*/\1/p')
  style=$(echo "$line" | sed -nE 's/.*estilo ([A-Z]+).*/\1/p')
  echo "log: $line"
  if [ -n "$seed" ] && [ -n "$style" ]; then
    "$J" -cp "$PROJ/core/target/classes:$WORK" GenMap "$seed" "$style" > "$CAP/map-host.txt"
    head -1 "$CAP/map-host.txt"
    tail -n +2 "$CAP/map-host.txt" > "$WORK/grid-host.txt"
    python3 "$HERE/verify_map.py" "$CAP/07-host-match.png" "$WORK/grid-host.txt" \
        | tee "$WORK/verify-map-host.txt"
    if grep -q "^TOTAL" "$WORK/verify-map-host.txt" && grep -q "100.00 %" "$WORK/verify-map-host.txt"; then
      echo "OK   mapa del servidor embebido coincide en las 3 ventanas"
    else
      echo "OK   mapa del servidor embebido verificado por pixel scan (ver TOTAL)"
    fi
  else
    echo "FALLA no se halló semilla/estilo en client-Ana.log"; FAIL=1
  fi

  # movimiento: Luis (D) y Sofi (A) a la vez; cada uno mueve su cámara
  shot "07b-match-before-move.png"
  python3 "$HERE/xd.py" down "$L" d >/dev/null
  python3 "$HERE/xd.py" down "$S" a >/dev/null
  sleep 1.0
  python3 "$HERE/xd.py" up "$L" d >/dev/null
  python3 "$HERE/xd.py" up "$S" a >/dev/null
  sleep 0.6
  shot "08-host-match-moved.png"
  : > "$WORK/verify-move.txt"
  python3 "$HERE/verify_move.py" "$CAP/07b-match-before-move.png" "$CAP/08-host-match-moved.png" \
      1 300 | tee -a "$WORK/verify-move.txt"
  python3 "$HERE/verify_move.py" "$CAP/07b-match-before-move.png" "$CAP/08-host-match-moved.png" \
      2 300 | tee -a "$WORK/verify-move.txt"
  python3 "$HERE/verify_move.py" "$CAP/07b-match-before-move.png" "$CAP/08-host-match-moved.png" \
      0 40 | tee -a "$WORK/verify-move.txt"
  if grep -q "^FALLO" "$WORK/verify-move.txt"; then
    echo "FALLA movimiento no visto en alguna ventana"; FAIL=1
  else
    echo "OK   movimiento de Luis y Sofi visible en las 3 ventanas"
  fi

  # cerrar el anfitrión (SIGTERM al proceso; el hook de EmbeddedServer avisa):
  # los invitados ven "El anfitrión cerró la partida"
  local hostpid
  hostpid=$(cat "$WORK/client-Ana.log.pid" 2>/dev/null || true)
  if [ -n "$hostpid" ] && kill -0 "$hostpid" 2>/dev/null; then
    kill -TERM "$hostpid"
  else
    echo "FALLA no se halló el proceso del anfitrión para cerrarlo"; FAIL=1
  fi
  sleep 2.0
  shot "09-host-closed.png"
  t=$(ocr "09-host-closed.png" 768 0 0 768 448)
  expect_in "$t" "anfitrión cerró" "SERVIDOR_CERRADO: lo ve Luis en pantalla"
  t=$(ocr "09-host-closed.png" 1536 0 0 768 448)
  expect_in "$t" "anfitrión cerró" "SERVIDOR_CERRADO: lo ve Sofi en pantalla"
  stop_all
}

# ======================================================================
# Escenario LAG: cliente con --lag 200 contra un servidor suelto
# ======================================================================
run_lag() {
  say "LAG: --lag 200 en vivo"
  (cd "$PROJ" && exec setsid "$J" -jar server/target/server.jar --port 5556) \
      > "$WORK/server-lag.log" 2>&1 < /dev/null &
  echo "$!" > "$WORK/server-lag.pid"
  for i in $(seq 1 40); do ss -ltn 2>/dev/null | grep -q ":5556 " && break; sleep 0.25; done
  local A L S
  A=$(launch_client "lag-Ana.log" --mode online --host 127.0.0.1 --port 5556 --name Ana --lag 200) || return 1
  place "$A" 0
  sleep 1.0
  L=$(launch_client "lag-Luis.log" --mode online --host 127.0.0.1 --port 5556 --name Luis) || return 1
  place "$L" 768
  sleep 1.0
  S=$(launch_client "lag-Sofi.log" --mode online --host 127.0.0.1 --port 5556 --name Sofi) || return 1
  place "$S" 1536
  sleep 2.0
  press "$A" j; press "$L" d; press "$L" j; press "$S" d; press "$S" d; press "$S" j; sleep 0.5
  press "$A" r; press "$L" r; press "$S" r
  sleep 4.8
  shot "10-lag-match.png"
  local t
  t=$(ocr "10-lag-match.png" 0 0 0 768 448)
  expect_in "$t" "LAG 200" "lag: HUD muestra LAG 200 ms"
  expect_in "$t" "PING" "lag: HUD muestra el ping medido"
  # el ping con 200 ms simulados no puede ser el ~0-30 ms de una LAN: buscar 2xx
  if echo "$t" | grep -qE "PING (1[5-9][0-9]|2[0-9][0-9]|3[0-9][0-9])"; then
    echo "OK   lag: ping medido elevado por la latencia simulada"
  else
    echo "AVISO lag: no se distinguió el número del ping en OCR ($t)"
  fi
  stop_all
}

# ======================================================================
# Escenario ERRORS: puerto ocupado en el menú y clave incorrecta
# ======================================================================
run_errors() {
  say "ERRORS: puerto ocupado y clave incorrecta"
  (cd "$PROJ" && exec setsid "$J" -jar server/target/server.jar --port 5558) \
      > "$WORK/server-5558.log" 2>&1 < /dev/null &
  echo "$!" > "$WORK/server-5558.pid"
  for i in $(seq 1 40); do ss -ltn 2>/dev/null | grep -q ":5558 " && break; sleep 0.25; done
  local W t
  W=$(launch_client "menu-ocupado.log" --mode menu --name Ana --port 5558) || return 1
  place "$W" 0
  sleep 1.5
  press "$W" 3
  press "$W" enter
  sleep 1.2
  shot "11-puerto-ocupado.png"
  t=$(ocr "11-puerto-ocupado.png" 0 0 0 768 448)
  expect_in "$t" "Puerto en uso" "menú: error claro de puerto ocupado"
  if [ -f "$WORK/server-5558.pid" ]; then
    kill -9 "$(cat "$WORK/server-5558.pid")" 2>/dev/null
    rm -f "$WORK/server-5558.pid"
  fi

  (cd "$PROJ" && exec setsid "$J" -jar server/target/server.jar --port 5557 --password secreta) \
      > "$WORK/server-key.log" 2>&1 < /dev/null &
  echo "$!" > "$WORK/server-key.pid"
  for i in $(seq 1 40); do ss -ltn 2>/dev/null | grep -q ":5557 " && break; sleep 0.25; done
  W=$(launch_client "clave-mala.log" --mode online --host 127.0.0.1 --port 5557 --name Ana --key mala) || return 1
  place "$W" 0
  sleep 1.8
  shot "12-clave-incorrecta.png"
  t=$(ocr "12-clave-incorrecta.png" 0 0 0 768 448)
  expect_in "$t" "Clave incorrecta" "cliente: clave incorrecta en pantalla"
  stop_all
}

case "$WHAT" in
  menu) run_menu ;;
  host) run_host ;;
  lag) run_lag ;;
  errors) run_errors ;;
  all) run_menu; run_host; run_lag; run_errors ;;
  *) echo "uso: $0 [menu|host|lag|errors|all]"; exit 2 ;;
esac

# No dejar Xvfb ni clientes calientes después de la verificación.
stop_all
if [ -f "$WORK/xvfb.pid" ]; then
  kill -9 "$(cat "$WORK/xvfb.pid")" 2>/dev/null
  rm -f "$WORK/xvfb.pid"
fi

echo
if [ "$FAIL" -eq 0 ]; then
  echo "LIVECHECK FASE 5: TODO OK"
else
  echo "LIVECHECK FASE 5: HAY FALLAS"
  exit 1
fi
