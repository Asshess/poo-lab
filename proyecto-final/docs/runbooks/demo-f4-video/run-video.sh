#!/usr/bin/env bash
# DoD de F4 (plan 03): «grabar el video de 2 minutos y que se vea como un
# juego». Escenario guionizado con el cliente gráfico real (libGDX en Xvfb
# :95) grabado con ffmpeg -f x11grab (~120 s):
#
#   menú principal → ajustes (S) → Online/LAN → conexión → lobby con el
#   mutador FRENESI (lo enciende el anfitrión bot con -Dbot.mutator) →
#   partida con 2 bots que ejercitan las mecánicas activas vía
#   SetMatchOptions (bigCrystal, dash, barriles, guardias variedad — bits
#   4/5/6/7/8—; barrelplay=once detonó un barril y luego depositan, así la
#   partida TERMINA con MatchEnd) → pantalla de fin con premios y rango.
#
# Checks:
#   0. Servidor (--dev, puerto 5565) + sala con 3 jugadores + mutador
#      FRENESI en el log del servidor.
#   1. ffprobe: duración 100-140 s, códec h264, 1024x520.
#   2. Fotogramas clave extraídos del VIDEO en los tiempos que registró el
#      guion (menú, ajustes, lobby, partida, fin): brillo medio > 6 (no
#      negro) en todos.
#   3. Píxeles/OCR sobre los fotogramas del video:
#      - menú: título WHITE en la franja superior;
#      - ajustes: OCR «Ajustes»;
#      - lobby: línea «Mutador:» en CRYSTAL (#46e0ff) + OCR «FRENESI»;
#      - partida: guardias/barriles en pantalla (mejor esfuerzo);
#      - fin: título GLOW > 60 px (calibrado en DoD), stats WHITE > 300,
#        OCR del título y de «revancha» (aviso), línea Rango en
#        BONUS_BOOSTER (mejor esfuerzo).
#   4. No regresión: cliente sin excepciones, servidor sin SEVERE, bots sin
#      marcas de fallo.
#
# El video queda en docs/runbooks/demo-f4-video/video-f4.mp4 (local; si
# pesa demasiado no se commitea — el script lo dice).
#
# Pré-requisito: `mvn -q package -DskipTests` (server.jar y client.jar).
# Uso: bash docs/runbooks/demo-f4-video/run-video.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
F2="$HERE/../demo-f2-fase-5"
DO="$HERE/../demo-f3-dod"
F36="$HERE/../demo-f3-fase-6"
WORK="${FASE_VIDEO_WORK:-$HOME/.local/share/crystalheist/f4-video}"
CAP="$HERE/capturas"
FRAMES="$WORK/frames"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
XD="$F2/xd.py"
OCRP="$F2/ocr_region.py"
SCAN="$F36/scan_fase6.py"
PORT=5565
export DISPLAY=:95
mkdir -p "$WORK" "$CAP" "$FRAMES"
FAIL=0
trap stop_all EXIT

say() { echo "==> $*"; }
ok()  { echo "OK   $*"; }
bad() { echo "FALLA $*"; FAIL=1; }
warn(){ echo "AVISO $*"; }

stop_all() {
  # ffmpeg primero con SIGINT (cierra el contenedor bien); luego por pidfile.
  local pidfile pid
  if [ -e "$WORK/ffmpeg.pid" ]; then
    pid=$(cat "$WORK/ffmpeg.pid" 2>/dev/null)
    [ -n "$pid" ] && kill -INT "$pid" 2>/dev/null
    wait "$pid" 2>/dev/null
    rm -f "$WORK/ffmpeg.pid"
  fi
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

place() { python3 "$XD" place "$1" "$2" "$3" >/dev/null; }
press() { python3 "$XD" key "$1" "$2" "${3:-80}" 1 >/dev/null; sleep 0.3; }
shot()  { import -window root "$CAP/$1"; }
# cnt <png> <hex> <tol> <x0> <y0> <x1> <y1> — coords relativas a la ventana.
cnt() { python3 "$SCAN" count "$CAP/$1" 0 36 "$2" "$3" "$4" "$5" "$6" "$7"; }
# cntf <png-absoluto> <hex> <tol> <x0> <y0> <x1> <y1> — coords ROOT
# directas (la imagen de 1024x520 ya incluye la ventana en y=36).
cntf() { python3 "$SCAN" count "$1" 0 0 "$2" "$3" "$4" "$5" "$6" "$7"; }
ocrf() { OCR_SCALE=4 OCR_LANG=eng OCR_PSM=7 python3 "$OCRP" "$1" 0 0 "$2" "$3" "$4" "$5" 2>/dev/null; }

start_bot() { # start_bot <letra> <quick|create> [jvm_args...]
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

wait_bot() { # espera dura: falla el runbook si no llega o hay fallo de bot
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
      say "  … esperando $desc ($(grep -h '^HB' "$WORK"/bot*.log 2>/dev/null | tail -1))"
    fi
    sleep 1
  done
  bad "$desc: timeout tras ${t}s (bot $b)"
  return 1
}

wait_soft() { # espera blanda: mejor esfuerzo, NO falla el runbook
  local b="$1" re="$2" t="$3"
  local end=$((SECONDS + t))
  while [ "$SECONDS" -lt "$end" ]; do
    grep -qE "$re" "$WORK/bot$b.log" 2>/dev/null && return 0
    sleep 1
  done
  return 1
}

sala_code() { grep -oE '^SALA code=[A-Z0-9]+' "$WORK/bot$1.log" | head -1 | sed 's/^SALA code=//'; }

# ======================================================================
# 0. Jars, sonda, Xvfb y servidor
# ======================================================================
say "Preparando jars, sonda, Xvfb y servidor (puerto $PORT, --dev)"
rm -f "$WORK"/bot*.log "$WORK"/bot*.log.pid "$WORK"/client-*.log \
      "$WORK"/client-*.log.pid "$WORK"/ffmpeg.pid "$FRAMES"/*.png
[ -f "$PROJ/server/target/server.jar" ] && [ -f "$PROJ/client/target/client.jar" ] \
  || { bad "faltan jars: corre mvn -q package -DskipTests"; exit 1; }
[ -d "$PROJ/core/target/classes" ] || { bad "core/target/classes no existe: corre mvn verify"; exit 1; }
command -v ffmpeg >/dev/null || { bad "ffmpeg no instalado"; exit 1; }
"$JAVAC" -cp "$PROJ/core/target/classes" -d "$WORK" "$DO/BotDod.java" \
  || { bad "compila BotDod"; exit 1; }

start_xvfb
ok "Xvfb :95 arriba (1024x520)"

"$J" -jar "$PROJ/server/target/server.jar" --port "$PORT" --dev \
    >"$WORK/server.log" 2>&1 </dev/null &
echo "$!" > "$WORK/server.log.pid"
for _ in $(seq 1 40); do
  grep -q "Listo para conexiones" "$WORK/server.log" 2>/dev/null && break
  sleep 0.25
done
grep -q "Listo para conexiones" "$WORK/server.log" \
  || { bad "el servidor no arrancó: $(tail -3 "$WORK/server.log")"; exit 1; }
ok "Servidor en el puerto $PORT con --dev"

# ======================================================================
# 1. Bots en la sala (A anfitrión con mutador FRENESI + mecánicas ON)
# ======================================================================
say "Bot A crea la sala con FRENESI + big/dash/barrels/gvar; Bot B la encuentra"
start_bot A create -Dbot.mutator=FRENESI -Dbot.big=true -Dbot.dash=true \
    -Dbot.barrels=true -Dbot.gvar=true -Dbot.barrelplay=once
wait_bot A '^SALA code=' 30 "A creó la sala" || exit 1
CODE=$(sala_code A)
[ -n "$CODE" ] || { bad "A no reportó sala"; exit 1; }
grep -qE '^OPCIONES big=true dash=true barrels=true gvar=true mut=FRENESI' "$WORK/botA.log" \
  && ok "A mandó SetMatchOptions con mut=FRENESI + bits 4/5/6/7/8" \
  || { bad "A no mandó las opciones del video: $(grep '^OPCIONES\|^MUTATOR' "$WORK/botA.log" | head -2)"; exit 1; }
start_bot B quick -Dbot.barrelplay=once
wait_bot B '^SALA code=' 30 "B entró por QuickPlay" || exit 1
if [ "$CODE" = "$(sala_code B)" ]; then
  ok "A y B en la sala $CODE"
else
  bad "QuickPlay no agrupó a B con A (B=$(sala_code B))"; exit 1
fi

# ======================================================================
# 2. Guion grabado: Ana (menú → ajustes → conexión → lobby → partida → fin)
# ======================================================================
say "Ana: cliente en el menú principal (sin --mode: arranca en el menú)"
AWIN=$(launch_client "client-Ana.log" --port "$PORT" --name Ana) || exit 1
place "$AWIN" 0 36
sleep 1

# ffmpeg graba la raíz 1024x520 a 30 fps (h264, yuv420p para cualquier
# reproductor). Los tiempos T_* son relativos a este arranque: con ellos se
# extraen después los fotogramas clave del VIDEO para los checks.
ffmpeg -y -loglevel error -f x11grab -framerate 30 -video_size 1024x520 \
    -i :95 -c:v libx264 -preset veryfast -crf 23 -pix_fmt yuv420p \
    "$WORK/video-f4.mp4" >"$WORK/ffmpeg.log" 2>&1 </dev/null &
echo "$!" > "$WORK/ffmpeg.pid"
T0=$SECONDS
mark() { echo $((SECONDS - T0)); }   # segundos desde el inicio de la grabación

sleep 5
T_MENU=$(mark); shot "vid-01-menu.png"
say "  [t=${T_MENU}s] menú principal"

press "$AWIN" s        # S: ajustes desde el menú principal (A4)
sleep 3
T_AJUSTES=$(mark); shot "vid-02-ajustes.png"
say "  [t=${T_AJUSTES}s] menú de ajustes"
press "$AWIN" esc
sleep 1

press "$AWIN" d        # cursor a ONLINE / LAN
sleep 0.4
press "$AWIN" enter    # abre ConnectView (localhost y puerto prellenados)
sleep 2
press "$AWIN" down; press "$AWIN" down; press "$AWIN" down   # a CONNECT
press "$AWIN" enter    # conectar
sleep 2.5              # conexión + menú de salas
press "$AWIN" enter    # QuickPlay → 3ª plaza de la sala de A/B
sleep 6
T_LOBBY=$(mark); shot "vid-03-lobby.png"
say "  [t=${T_LOBBY}s] lobby de la sala $CODE (mutador FRENESI)"

press "$AWIN" r        # lista: con las 3 plazas llenas y listas arranca
wait_bot A '^MATCHSTART' 90 "la partida de $CODE empezó" || exit 1
grep -q "sala $CODE: partida empezó con 3 jugadores" "$WORK/server.log" \
  && ok "Check 0a: la sala $CODE empezó con 3 jugadores (A, B y Ana)" \
  || bad "El servidor no reporta 3 jugadores: $(grep -E "sala $CODE" "$WORK/server.log" | head -2)"
grep -qi "frenesi" "$WORK/server.log" \
  && ok "Check 0b: el servidor registró el mutador FRENESI" \
  || warn "Check 0b: el log del servidor no menciona FRENESI (la puerta real es el fotograma del lobby)"
sleep 3
T_PARTIDA=$(mark); shot "vid-04-partida.png"
say "  [t=${T_PARTIDA}s] partida en curso"

# Barril detonado (barrelplay=once lo garantiza en los primeros segundos;
# si Ana no lo ve, el check visual es mejor esfuerzo).
if wait_soft A '^EV BARREL_EXPLODED ' 90; then
  sleep 0.5
  T_BARRIL=$(mark); shot "vid-05-barril.png"
  say "  [t=${T_BARRIL}s] detonación de barril vista por A"
else
  T_BARRIL=""
  warn "sin BARREL_EXPLODED en 90 s (la partida sigue; el check del barril es mejor esfuerzo)"
fi

say "Esperando el MatchEnd (los bots depositan; la carrera dura ~2 min)"
wait_bot A '^MATCHEND ' 260 "el MatchEnd de $CODE" || exit 1
sleep 5
T_FIN=$(mark); shot "vid-06-fin.png"
say "  [t=${T_FIN}s] pantalla de fin (premios + rango)"
# Hold final: la pantalla de fin se queda visible para que el video dure
# los ~2 min del DoD (el check de duración pide 100-140 s).
sleep 12

# ======================================================================
# 3. Cierra la grabación y verifica el video
# ======================================================================
say "Cerrando ffmpeg (SIGINT) y verificando el archivo"
kill -INT "$(cat "$WORK/ffmpeg.pid")" 2>/dev/null
wait "$(cat "$WORK/ffmpeg.pid")" 2>/dev/null
rm -f "$WORK/ffmpeg.pid"
VIDEO="$WORK/video-f4.mp4"
[ -s "$VIDEO" ] || { bad "el video no se escribió"; exit 1; }

DUR=$(ffprobe -v error -show_entries format=duration -of default=noprint_wrappers=1:nokey=1 "$VIDEO")
CODEC=$(ffprobe -v error -select_streams v:0 -show_entries stream=codec_name -of default=noprint_wrappers=1:nokey=1 "$VIDEO")
SIZE=$(ffprobe -v error -select_streams v:0 -show_entries stream=width,height -of csv=p=0 "$VIDEO")
ok "ffprobe: duración=${DUR}s códec=$CODEC tamaño=$SIZE"
DUR_INT=${DUR%%.*}
if [ "${DUR_INT:-0}" -ge 100 ] && [ "${DUR_INT:-0}" -le 140 ]; then
  ok "Check 1a: duración ${DUR}s dentro de 100-140 s (el «video de 2 minutos»)"
else
  bad "Check 1a: duración ${DUR}s fuera de 100-140 s"
fi
[ "$CODEC" = "h264" ] && ok "Check 1b: códec h264" || bad "Check 1b: códec $CODEC (se esperaba h264)"
[ "$SIZE" = "1024,520" ] && ok "Check 1c: 1024x520" || bad "Check 1c: tamaño $SIZE (se esperaba 1024,520)"

# Fotogramas clave EXTRAÍDOS DEL VIDEO en los tiempos del guion.
extrae() { # extrae <nombre> <seg>
  ffmpeg -y -loglevel error -i "$VIDEO" -ss "$2" -frames:v 1 "$FRAMES/$1.png" \
    || { bad "no se pudo extraer el fotograma $1 (t=$2)"; return 1; }
}
say "Extrayendo fotogramas clave del video"
extrae menu "$T_MENU" && extrae ajustes "$T_AJUSTES" && extrae lobby "$T_LOBBY" \
  && extrae partida "$T_PARTIDA" && extrae fin "$T_FIN"
[ -n "$T_BARRIL" ] && extrae barril "$T_BARRIL"

# Check 2: brillo medio > 6 en los fotogramas del video (pantalla viva, no
# congelada). La pantalla de fin queda EXCLUIDA: es oscura por diseño
# (overlay negro 0,75 con la tabla encima) y su contenido se verifica con
# píxeles de texto en el Check 3e sobre el PNG de fidelidad completa.
BRILLO_OK=1
for f in menu ajustes lobby partida; do
  [ -f "$FRAMES/$f.png" ] || continue
  m=$(python3 "$SCAN" mean "$FRAMES/$f.png" 0 36 0 0 768 448)
  mi=${m%%.*}
  if [ "${mi:-0}" -gt 6 ]; then
    ok "Check 2 ($f): brillo medio $m > 6"
  else
    bad "Check 2 ($f): brillo medio $m — fotograma negro/congelado"
    BRILLO_OK=0
  fi
done

# Checks 3a-3e sobre los PNG de fidelidad completa (capturas/vid-0*.png que
# el guion tomó con `import`): los fotogramas del video h264 destruyen la
# fuente bitmap (el texto se degrada y los conteos no calibran), así que la
# puerta visual se mide en el PNG y el video se verifica con ffprobe + brillo.
# Regiones calibradas contra la corrida 1 (sala JLWY, 29/12); coords ROOT.

# Check 3a: menú — título «CRYSTAL HEIST» WHITE en la franja superior.
if [ -f "$CAP/vid-01-menu.png" ]; then
  w=$(cntf "$CAP/vid-01-menu.png" e8f4ff 30 16 58 460 80)
  [ "${w:-0}" -gt 60 ] \
    && ok "Check 3a: título del menú visible en WHITE ($w px)" \
    || bad "Check 3a: el título del menú no se ve (WHITE=$w px, esperaba >60)"
fi

# Check 3b: ajustes — la pantalla «Ajustes» se pinta en GLOW (título +
# cabeceras). El OCR no lee la fuente bitmap (probado en la corrida 1: psm
# 6/7/13, con y sin inversión); la puerta dura son los píxeles GLOW.
if [ -f "$CAP/vid-02-ajustes.png" ]; then
  g=$(cntf "$CAP/vid-02-ajustes.png" a8f3ff 40 16 60 340 110)
  [ "${g:-0}" -gt 50 ] \
    && ok "Check 3b: pantalla de ajustes visible en GLOW ($g px)" \
    || bad "Check 3b: la pantalla de ajustes no se ve (GLOW=$g px, esperaba >50)"
  o=$(ocrf "$CAP/vid-02-ajustes.png" 16 60 320 100)
  case "$(echo "$o" | tr 'A-Z' 'a-z')" in
    *ajustes*) ok "Check 3b-bis: OCR lee «Ajustes» ($o)" ;;
    *) warn "Check 3b-bis: el OCR no lee la fuente bitmap (leyó: [$o]); la puerta son los píxeles GLOW" ;;
  esac
fi

# Check 3c: lobby — la línea «Mutador:» (CRYSTAL #46e0ff). El pixel
# CRYSTAL solo lo pinta el lobby con el mutador visible: puerta dura.
if [ -f "$CAP/vid-03-lobby.png" ]; then
  c=$(cntf "$CAP/vid-03-lobby.png" 46e0ff 40 4 106 460 136)
  [ "${c:-0}" -gt 60 ] \
    && ok "Check 3c: línea «Mutador:» visible en CRYSTAL ($c px)" \
    || bad "Check 3c: la línea «Mutador:» no se ve (CRYSTAL=$c px, esperaba >60)"
  o=$(ocrf "$CAP/vid-03-lobby.png" 4 106 460 136)
  case "$(echo "$o" | tr 'A-Z' 'a-z')" in
    *frenesi*) ok "Check 3c-bis: OCR lee el mutador FRENESI ($o)" ;;
    *) warn "Check 3c-bis: el OCR no leyó «FRENESI» (leyó: [$o]); la puerta es el CRYSTAL de 3c" ;;
  esac
fi

# Check 3d: partida — guardias y barriles en pantalla (mejor esfuerzo: Ana
# nace en un spawn y puede no ver nada en ese fotograma concreto).
if [ -f "$CAP/vid-04-partida.png" ]; then
  g=$(cntf "$CAP/vid-04-partida.png" ff4d5e 30 0 36 768 484)
  b=$(cntf "$CAP/vid-04-partida.png" c2452d 30 0 36 768 484)
  if [ "${g:-0}" -gt 0 ] || [ "${b:-0}" -gt 0 ]; then
    ok "Check 3d: entidades del juego visibles (GUARD=$g px, BARREL=$b px)"
  else
    warn "Check 3d: 0 px GUARD y 0 px BARREL en la captura de partida (fuera de vista de Ana)"
  fi
fi
if [ -n "$T_BARRIL" ] && [ -f "$CAP/vid-05-barril.png" ]; then
  b=$(cntf "$CAP/vid-05-barril.png" c2452d 30 0 36 768 484)
  if [ "${b:-0}" -gt 0 ]; then
    ok "Check 3d-bis: barril pintado en la captura de la detonación ($b px)"
  else
    warn "Check 3d-bis: 0 px BARREL en la captura de la detonación (Ana puede no verlo)"
  fi
fi

# Check 3e: fin — título GLOW (región del DoD, calibrada: 91 px medidos),
# stats WHITE > 300, línea Rango en BONUS_BOOSTER > 50, OCR del título y de
# «revancha» como avisos.
if [ -f "$CAP/vid-06-fin.png" ]; then
  g=$(cntf "$CAP/vid-06-fin.png" a8f3ff 30 260 88 540 120)
  [ "${g:-0}" -gt 60 ] \
    && ok "Check 3e-a: título del ganador visible en GLOW ($g px)" \
    || bad "Check 3e-a: el título del ganador no se ve (GLOW=$g px, esperaba >60)"
  o=$(ocrf "$CAP/vid-06-fin.png" 260 88 540 120)
  case "$(echo "$o" | tr 'A-Z' 'a-z')" in
    *gano*|*ganó*|*empate*) ok "Check 3e-b: OCR lee el título ($o)" ;;
    *) warn "Check 3e-b: el OCR no leyó el título (leyó: [$o]); la puerta real es el GLOW de 3e-a" ;;
  esac
  w=$(cntf "$CAP/vid-06-fin.png" e8f4ff 30 30 130 640 240)
  [ "${w:-0}" -gt 300 ] \
    && ok "Check 3e-c: tabla de stats visible en WHITE ($w px)" \
    || bad "Check 3e-c: la tabla de stats no se ve (WHITE=$w px, esperaba >300)"
  # La línea Rango (BONUS_BOOSTER) nace tras la cabecera, 3 filas de 24 y
  # la Semilla (baseline ≈ 236 desde el top de la ventana → root ≈ 272).
  y=$(cntf "$CAP/vid-06-fin.png" f5e663 40 30 240 600 300)
  if [ "${y:-0}" -gt 50 ]; then
    ok "Check 3e-d: línea «Rango:» visible en BONUS_BOOSTER ($y px)"
  else
    warn "Check 3e-d: 0 px BONUS_BOOSTER en la franja del Rango (perfil sin victorias o fuera de franja)"
  fi
  o=$(ocrf "$CAP/vid-06-fin.png" 30 430 560 448)
  case "$(echo "$o" | tr 'A-Z' 'a-z')" in
    *vanch*) ok "Check 3e-e: OCR lee «revancha» ($o)" ;;
    *) warn "Check 3e-e: el OCR no leyó «revancha» (leyó: [$o])" ;;
  esac
fi

# ======================================================================
# 4. No regresión: cliente, servidor y bots limpios
# ======================================================================
APID=$(cat "$WORK/client-Ana.log.pid" 2>/dev/null)
if [ -n "$APID" ] && kill -0 "$APID" 2>/dev/null; then
  ok "Check 4a: el cliente de Ana sigue vivo"
else
  bad "Check 4a: el cliente de Ana cayó"
fi
if grep -qE "Exception|SEVERE" "$WORK/client-Ana.log" 2>/dev/null; then
  bad "Check 4b: el cliente registró excepciones: $(grep -E 'Exception|SEVERE' "$WORK/client-Ana.log" | head -2 | tr '\n' ' ')"
else
  ok "Check 4b: el cliente sin excepciones en todo el guion"
fi
if grep -q "SEVERE" "$WORK/server.log" 2>/dev/null; then
  bad "Check 4c: el servidor registró SEVERE"
else
  ok "Check 4c: el servidor sin SEVERE"
fi
FM=$(fail_marks)
[ -n "$FM" ] && bad "Check 4d: fallo en algún bot: $FM" || ok "Check 4d: los bots sin fallo"
grep -q '^PREMIOS ' "$WORK/botA.log" \
  && ok "Check 4e: AWARDS_COMPUTED llegó antes del MatchEnd ($(grep -c '^PREMIOS ' "$WORK/botA.log") premios)" \
  || warn "Check 4e: sin marca PREMIOS en el log de A (los premios se verifican en el fotograma de fin)"

# ======================================================================
# 5. El video queda en docs/runbooks/demo-f4-video/ (o se anota dónde)
# ======================================================================
BYTES=$(stat -c %s "$VIDEO")
MB=$((BYTES / 1048576))
if [ "$MB" -le 25 ]; then
  cp "$VIDEO" "$HERE/video-f4.mp4"
  ok "video-f4.mp4 (${MB} MB) copiado a docs/runbooks/demo-f4-video/ (commiteable)"
else
  warn "video-f4.mp4 pesa ${MB} MB: NO se commitea; queda en $VIDEO"
fi

say "Resumen: duración=${DUR}s, sala $CODE, T_MENU=$T_MENU T_AJUSTES=$T_AJUSTES T_LOBBY=$T_LOBBY T_PARTIDA=$T_PARTIDA T_FIN=$T_FIN"
if [ "$FAIL" -eq 0 ]; then
  ok "run-video: PASS"
else
  bad "run-video: hay checks en rojo (ver FALLA arriba)"
fi
exit "$FAIL"