#!/usr/bin/env bash
# Recorrido vivo del DoD de F3 fase 7 (PROMPT-F3 §Fase 7):
# «2 partidas simultáneas sin mezclarse (en vivo: 6 clientes en 2 salas)
# y Partida rápida funcionando».
#
# Escenario (servidor multi-sala, maxRooms=4; 6 clientes + Ana):
#   BotA/BotB — QuickPlay: A crea la sala 1 (CODE1), B la encuentra (misma).
#   Ana       — cliente gráfico (Xvfb :95, ventana 768x448 en x=0, y=36):
#               menú de salas (00-menu), lista de públicas (01-lista),
#               lobby con código enorme (02-lobby), pantalla de fin
#               (03-fin). Entra a CODE1 con QuickPlay (ENTER) y se lista (R).
#   BotD      — CreateRoom(PUBLIC): crea la sala 2 (CODE2 ≠ CODE1).
#   BotE/F    — QuickPlay: CODE1 ya está llena/en partida, así que caen en
#               CODE2 (la única pública con puesto). D+E+F llenan y listan
#               CODE2 → segunda partida simultánea.
#   Revancha  — D/E/F arrancan con 5º argumento "rematch": tras el MatchEnd
#               piden revancha y esperan el nuevo MatchStart (semilla
#               nueva). Verifica en vivo el 3.15 (pantalla de fin con
#               Revancha) que en fase 6 quedó como SIN VERIFICAR.
#
# Cadena de verificación (checks):
#   0.  Servidor arranca en modo multi-sala (log: «salas múltiples, máx. 4»).
#   1.  QuickPlay agrupa a A y B en la misma sala CODE1.
#   2.  El menú de salas de Ana se dibuja (OCR «Elige una sala» + GLOW).
#   3.  CreateRoom de D: CODE2 ≠ CODE1 y log «sala CODE2 creada (PUBLIC)».
#   4.  La lista de públicas crece (WALL_TOP 00-menu → 01-lista: una fila
#       más; el refresco ~3 s lo trajo el servidor, el cliente solo refleja).
#   5.  Lobby de Ana: código ENORME en GLOW (esquina superior derecha) +
#       OCR lee CODE1 + chip de visibilidad en CRYSTAL («PÚBLICA»).
#   6.  CODE1 arranca con 3 jugadores (A, B listos + Ana con R) y el
#       anfitrión es A (hostId del MatchStart = id de A).
#   7.  QuickPlay pone a E y F en CODE2 (única pública con puesto libre).
#   8.  CODE2 arranca con 3 jugadores y anfitrión D ≠ anfitrión de CODE1.
#   9.  Los MatchEnd no se mezclan: 3 ids por sala, los ids conocidos están
#       en su sala y los conjuntos de ambas salas son disjuntos (el tercer
#       id de CODE1 es el de Ana, cuyo id no conoce el script).
#   10. Log del servidor: «partida terminó» en las dos salas.
#   11. Pantalla de fin de Ana: OCR «revancha» + GLOW en la franja inferior.
#   12. Revancha en vivo: los 3 bots de CODE2 la piden; arranca una segunda
#       partida en CODE2 con semilla DISTINTA (log: 2.º «partida empezó»).
#
# Lo que NO se verifica aquí (queda en docs/runbooks/checkpoint-F3-fase-7.md):
#   - La revancha JUGADA hasta el final (los bots salen tras el 2.º
#     MatchStart; basta para probar que el servidor la arranca con semilla
#     nueva). El reset de banners/cooldown en revancha (fix a80387d, fase 6)
#     sigue cubierto por tests y revisión de código.
#   - «Salir» (ESC) desde la pantalla de fin y desde el lobby: cubierto por
#     NetSessionTest (leaveRoom + guarda del RoomUpdate rancio) — exigiría
#     reconectar clientes en vivo.
#   - Unirse con código escrito a mano (JOIN_ROOM) y salas privadas:
#     cubiertos por MultiRoomTest/MultiRoomIntegrationTest y por el camino
#     de QuickPlay/CreateRoom que sí se exercise aquí.
#   - Cierre de sala inactiva a 10 min (15 §3): diferido (decisión en
#     docs/decisiones.md); la sala vacía cierra a los 10 s (F2).
#
# Pré-requisito: `mvn -q package` (server.jar y client.jar) antes de
# correrlo. Uso: bash docs/runbooks/demo-f3-fase-7/run-fase7.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
F2="$HERE/../demo-f2-fase-5"
F36="$HERE/../demo-f3-fase-6"
WORK="${FASE7_WORK:-$HOME/.local/share/crystalheist/f3-fase-7}"
CAP="$HERE/capturas"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
XD="$F2/xd.py"
OCRP="$F2/ocr_region.py"
SCAN="$F36/scan_fase6.py"
BOT="$HERE/BotFase7.java"
PORT=5557
export DISPLAY=:95
mkdir -p "$WORK" "$CAP"
FAIL=0
trap stop_all EXIT

# Colores (GameView.Palette): GLOW del código grande y de «Elige una sala»
# y de la franja de revancha; WALL_TOP de las filas de la lista; CRYSTAL del
# chip «PÚBLICA» (sala pública).
GLOW=a8f3ff
WHITE=e8f4ff
CRYSTAL=46e0ff
WALL_TOP=3d5474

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
  # El pid viene con espacios iniciales (formato del lock de X), por eso el
  # grep no ancla al principio de línea.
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
shot() { import -window root "$CAP/$1"; }
# cnt <png> <hex> <tol> <x0> <y0> <x1> <y1> — coords relativas a la ventana.
cnt() { python3 "$SCAN" count "$CAP/$1" 0 36 "$2" "$3" "$4" "$5" "$6" "$7"; }
ocr() { python3 "$OCRP" "$CAP/$1" 0 36 "$2" "$3" "$4" "$5" 2>/dev/null; }

start_bot() { # start_bot <letra> <quick|create> [rematch]
  local letra="$1" accion="$2" modo="${3:-}"
  # shellcheck disable=SC2086
  "$J" -cp "$PROJ/core/target/classes:$WORK" BotFase7 localhost "$PORT" \
      "$letra" "$accion" $modo \
      >"$WORK/bot$letra.log" 2>&1 </dev/null &
  echo "$!" > "$WORK/bot$letra.log.pid"
}

# Marcas de fallo de cualquier bot (un bot que sale mal contamina el resto
# del recorrido: se falla sin gastar el timeout completo).
fail_marks() {
  grep -hE 'TIMEOUT_BOT|READER_END|SIN_MATCHEND|ERROREMSG|TIMEOUT_MATCHSTART|TIMEOUT_REVANCHA' \
      "$WORK"/bot*.log 2>/dev/null | head -1
}

# wait_bot <letra> <regex> <timeout_s> <descripción>: espera una marca en el
# log de UN bot; vigila los fallos de todos y da latido cada 30 s.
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

# Extractores de marcas de los bots.
sala_code() { grep -oE '^SALA code=[A-Z0-9]+' "$WORK/bot$1.log" | head -1 | sed 's/^SALA code=//'; }
bot_id()    { grep -oE '^ID=[0-9]+' "$WORK/bot$1.log" | head -1 | cut -d= -f2; }
ms_host()   { grep -oE '^MATCHSTART .*host=[0-9]+' "$WORK/bot$1.log" | head -1 | grep -oE 'host=[0-9]+' | cut -d= -f2; }
me_ids()    { grep -E '^MATCHEND' "$WORK/bot$1.log" | head -1 | grep -oE 'ids=[0-9,]+' | cut -d= -f2 | tr ',' ' '; }
rev_seed()  { grep -oE '^REVANCHAS ok seed=-?[0-9]+' "$WORK/bot$1.log" | head -1 | grep -oE 'seed=-?[0-9]+' | cut -d= -f2; }
first_seed(){ grep -E '^MATCHSTART' "$WORK/bot$1.log" | head -1 | grep -oE 'seed=-?[0-9]+' | cut -d= -f2; }

# ======================================================================
# 0. Jars, sonda, Xvfb y servidor multi-sala
# ======================================================================
say "Preparando jars y compilando la sonda BotFase7"
# Logs de la corrida anterior: fail_marks vigila TODOS los bot*.log en cada
# wait_bot, y un READER_END rancio de una corrida previa (los bots que no se
# relanzan hasta un check posterior) mata el check 1 en el primer segundo.
# server.log y xvfb.log no hace falta borrarlos: el redirect al lanzarlos
# los trunca.
rm -f "$WORK"/bot*.log "$WORK"/bot*.log.pid "$WORK"/client-*.log "$WORK"/client-*.log.pid
[ -f "$PROJ/server/target/server.jar" ] && [ -f "$PROJ/client/target/client.jar" ] \
  || { bad "faltan jars: corre mvn -q package antes"; exit 1; }
[ -d "$PROJ/core/target/classes" ] || { bad "core/target/classes no existe: corre mvn verify"; exit 1; }
"$JAVAC" -cp "$PROJ/core/target/classes" -d "$WORK" "$BOT" \
  || { bad "compila BotFase7"; exit 1; }

start_xvfb

"$J" -jar "$PROJ/server/target/server.jar" --port "$PORT" \
    >"$WORK/server.log" 2>&1 </dev/null &
echo "$!" > "$WORK/server.log.pid"
for _ in $(seq 1 40); do
  grep -q "Listo para conexiones" "$WORK/server.log" 2>/dev/null && break
  sleep 0.25
done
grep -q "Listo para conexiones" "$WORK/server.log" \
  || { bad "el servidor no arrancó: $(tail -3 "$WORK/server.log")"; exit 1; }
grep -q "salas múltiples" "$WORK/server.log" \
  && ok "Check 0: servidor en modo multi-sala — $(grep -oE 'salas múltiples.*' "$WORK/server.log" | head -1)" \
  || bad "Check 0: el servidor no reporta modo multi-sala: $(grep -E 'escuchando' "$WORK/server.log" | head -1)"

# ======================================================================
# 1. A y B por QuickPlay → misma sala (CODE1)
# ======================================================================
say "Bots A y B: QuickPlay (A crea la sala 1; B la encuentra)"
start_bot A quick
wait_bot A '^SALA code=' 30 "A entró por QuickPlay" || exit 1
CODE1=$(sala_code A); A_ID=$(bot_id A)
[ -n "$CODE1" ] && [ -n "$A_ID" ] || { bad "A no reportó sala/id"; exit 1; }
start_bot B quick
wait_bot B '^SALA code=' 30 "B entró por QuickPlay" || exit 1
CODE1B=$(sala_code B); B_ID=$(bot_id B)
if [ "$CODE1" = "$CODE1B" ]; then
  ok "Check 1: QuickPlay agrupó a A y B en la sala $CODE1 (ids A=$A_ID B=$B_ID)"
else
  bad "Check 1: QuickPlay no los agrupó (A=$CODE1 B=$CODE1B)"
fi

# ======================================================================
# 2. Ana: menú de salas (00-menu)
# ======================================================================
say "Ana: cliente online en Xvfb (menú de salas)"
AWIN=$(launch_client "client-Ana.log" --mode online --host localhost --port "$PORT" --name Ana) || exit 1
place "$AWIN" 0
sleep 2.5
shot "00-menu.png"
ocrmenu=$(ocr "00-menu.png" 10 44 330 66)
glown=$(cnt "00-menu.png" "$GLOW" 30 10 44 330 66)
case "$(echo "$ocrmenu" | tr 'A-Z' 'a-z')" in
  *elig*|*sala*)
    ok "Check 2: el menú se dibuja (OCR título: [$ocrmenu], GLOW=$glown px)" ;;
  *)
    bad "Check 2: el OCR no leyó el título del menú (leyó: [$ocrmenu], GLOW=$glown px)" ;;
esac
# Fila de la lista en 00-menu (solo CODE1): referencia para el check 4.
n00=$(cnt "00-menu.png" "$WALL_TOP" 25 50 284 430 376)
say "  (WALL_TOP en la franja de lista: $n00 px con 1 sala)"

# ======================================================================
# 3. D crea la sala 2 (CODE2)
# ======================================================================
say "Bot D: CreateRoom(PUBLIC)"
# D/E/F van en modo revancha (5.º argumento): tras el MatchEnd piden otra
# vez (Rematch) y esperan el nuevo MatchStart — el check 12 lo verifica.
start_bot D create rematch
wait_bot D '^SALA code=' 30 "D creó su sala" || exit 1
CODE2=$(sala_code D); D_ID=$(bot_id D)
if [ -n "$CODE2" ] && [ "$CODE2" != "$CODE1" ]; then
  ok "Check 3: D creó la sala $CODE2 ≠ $CODE1 (id D=$D_ID)"
else
  bad "Check 3: CreateRoom no creó una sala distinta (D=$CODE2 A=$CODE1)"
fi
grep -q "sala $CODE2 creada (PUBLIC)" "$WORK/server.log" \
  && ok "Check 3b: el servidor la registró: $(grep -oE "sala $CODE2 creada.*" "$WORK/server.log" | head -1)" \
  || bad "Check 3b: el servidor no registró la creación de $CODE2"

# ======================================================================
# 4. Lista de públicas crece (01-lista)
# ======================================================================
say "Esperando el refresco ~3 s de la lista de Ana"
sleep 3.5
shot "01-lista.png"
n01=$(cnt "01-lista.png" "$WALL_TOP" 25 50 284 430 376)
ocrlist=$(ocr "01-lista.png" 50 284 430 376)
if [ "$n01" -gt $((n00 + 40)) ]; then
  ok "Check 4: la lista creció con CODE2 (WALL_TOP $n00 → $n01 px)"
else
  bad "Check 4: la lista no creció (WALL_TOP $n00 → $n01 px; esperaba +40)"
fi
say "  (OCR de la lista: [$ocrlist] — el de códigos pequeños es orientativo)"

# ======================================================================
# 5. Ana entra a CODE1 (QuickPlay) → lobby con código enorme (02-lobby)
# ======================================================================
say "Ana: ENTER (QuickPlay) → entra a la pública más antigua con puesto"
press "$AWIN" enter
sleep 1.5
shot "02-lobby.png"
glowcode=$(cnt "02-lobby.png" "$GLOW" 30 605 44 745 88)
# El código enorme (fuente 2.3× con glow): psm 6 (bloque) no lo lee a
# ningún escalado; psm 8 (palabra suelta) + 4× + eng lo lee exacto (con la
# confusión Q↔O que se trata abajo).
ocrcode=$(OCR_SCALE=4 OCR_LANG=eng OCR_PSM=8 python3 "$OCRP" "$CAP/02-lobby.png" \
    0 36 600 42 760 90 2>/dev/null)
cryschip=$(cnt "02-lobby.png" "$CRYSTAL" 30 605 88 745 108)
# Umbral calibrado contra 3 corridas con códigos distintos: la forma de los
# glifos cambia mucho el conteo (ZQGJ=397, DVQV=309, UYDP=192 — las letras
# finas U/Y/J iluminan menos píxeles que las redondas Q/O). >100 separa
# «dibujado» (cientos de px) de «no dibujado» (0); la legibilidad la prueba
# el OCR del check 5b.
if [ "$glowcode" -gt 100 ]; then
  ok "Check 5a: código enorme visible en GLOW ($glowcode px, OCR: [$ocrcode])"
else
  bad "Check 5a: el código enorme no se ve (GLOW=$glowcode px, esperaba >100)"
fi
ocrnorm=$(echo "$ocrcode" | tr -cd 'A-Z0-9')
# La confusión Q↔O (y parecidas) es una debilidad conocida de tesseract con
# texto brillante: se da el código por leído si aparecen ≥3 de sus 4 letras
# (el GLOW >250 ya prueba el bloque enorme; el OCR confirma las letras).
HITS=0
for ((i = 0; i < ${#CODE1}; i++)); do
  ch=${CODE1:i:1}
  case "$ocrnorm" in *"$ch"*) HITS=$((HITS + 1)) ;; esac
done
if [ "$HITS" -ge 3 ]; then
  ok "Check 5b: el OCR lee el código $CODE1 del lobby ([$ocrnorm], $HITS/4 letras)"
else
  bad "Check 5b: el OCR no leyó $CODE1 (leyó: [$ocrnorm], $HITS/4 letras)"
fi
[ "$cryschip" -gt 30 ] \
  && ok "Check 5c: chip de visibilidad «PÚBLICA» en CRYSTAL ($cryschip px)" \
  || bad "Check 5c: el chip de visibilidad no se ve (CRYSTAL=$cryschip px, esperaba >30)"

# ======================================================================
# 6. Ana se lista (R) → CODE1 arranca con 3 jugadores
# ======================================================================
say "Ana: R (listo) → la sala $CODE1 arranca (A y B ya estaban listos)"
press "$AWIN" r
wait_bot A '^MATCHSTART' 60 "la partida de $CODE1 empezó" || exit 1
HOSTA=$(ms_host A)
grep -q "sala $CODE1: partida empezó con 3 jugadores" "$WORK/server.log" \
  && ok "Check 6: $CODE1 empezó con 3 jugadores (host=$HOSTA)" \
  || bad "Check 6: el servidor no reporta 3 jugadores en $CODE1: $(grep -E "sala $CODE1" "$WORK/server.log" | head -2)"
if [ "$HOSTA" = "$A_ID" ]; then
  ok "Check 6b: el anfitrión de $CODE1 es A (quien la creó por QuickPlay)"
else
  bad "Check 6b: anfitrión inesperado (host=$HOSTA, A=$A_ID)"
fi

# ======================================================================
# 7. E y F por QuickPlay → CODE2 (única pública con puesto)
# ======================================================================
say "Bots E y F: QuickPlay (CODE1 llena/en partida → caen en $CODE2)"
start_bot E quick rematch
wait_bot E '^SALA code=' 30 "E entró por QuickPlay" || exit 1
CODE2E=$(sala_code E); E_ID=$(bot_id E)
if [ "$CODE2E" = "$CODE2" ]; then
  ok "Check 7a: QuickPlay puso a E en $CODE2 (id E=$E_ID)"
else
  bad "Check 7a: E cayó en $CODE2E en vez de $CODE2"
fi
start_bot F quick rematch
wait_bot F '^SALA code=' 30 "F entró por QuickPlay" || exit 1
CODE2F=$(sala_code F); F_ID=$(bot_id F)
if [ "$CODE2F" = "$CODE2" ]; then
  ok "Check 7b: QuickPlay puso a F en $CODE2 (id F=$F_ID)"
else
  bad "Check 7b: F cayó en $CODE2F en vez de $CODE2"
fi

# ======================================================================
# 8. CODE2 arranca con 3 jugadores y otro anfitrión
# ======================================================================
say "Esperando el MATCHSTART de $CODE2 (D, E y F listos)"
wait_bot D '^MATCHSTART' 60 "la partida de $CODE2 empezó" || exit 1
HOSTD=$(ms_host D)
grep -q "sala $CODE2: partida empezó con 3 jugadores" "$WORK/server.log" \
  && ok "Check 8: $CODE2 empezó con 3 jugadores (host=$HOSTD)" \
  || bad "Check 8: el servidor no reporta 3 jugadores en $CODE2"
if [ "$HOSTD" = "$D_ID" ] && [ "$HOSTD" != "$HOSTA" ]; then
  ok "Check 8b: anfitriones distintos — $CODE1→A($A_ID), $CODE2→D($D_ID)"
else
  bad "Check 8b: anfitriones inesperados (host $CODE2=$HOSTD, D=$D_ID, host $CODE1=$HOSTA)"
fi

# ======================================================================
# 9-10. Las dos partidas terminan sin mezclarse
# ======================================================================
say "Esperando los MatchEnd (la carrera dura ~2-4 min por sala; en paralelo)"
wait_bot A '^MATCHEND' 600 "$CODE1 terminó" || exit 1
wait_bot D '^MATCHEND' 600 "$CODE2 terminó" || exit 1
IDS1=$(me_ids A); IDS2=$(me_ids D)
IDS1N=$(echo $IDS1 | tr ' ' '\n' | sort -u | tr '\n' ' ')
IDS2N=$(echo $IDS2 | tr ' ' '\n' | sort -u | tr '\n' ' ')
N1=$(echo $IDS1 | wc -w); N2=$(echo $IDS2 | wc -w)
MISS1=""; MISS2=""
for id in $A_ID $B_ID; do
  echo " $IDS1 " | grep -q " $id " || MISS1="$MISS1 $id"
done
for id in $D_ID $E_ID $F_ID; do
  echo " $IDS2 " | grep -q " $id " || MISS2="$MISS2 $id"
done
COMMON=$(comm -12 <(echo $IDS1 | tr ' ' '\n' | sort -u) <(echo $IDS2 | tr ' ' '\n' | sort -u) | tr -d '\n')
if [ "$N1" = "3" ] && [ -z "$MISS1" ]; then
  ok "Check 9a: MatchEnd de $CODE1 con 3 ids, incluye A y B (Ana es el 3.º): [$IDS1N]"
else
  bad "Check 9a: MatchEnd de $CODE1 raro (ids=[$IDS1N], faltan:$MISS1)"
fi
if [ "$N2" = "3" ] && [ -z "$MISS2" ]; then
  ok "Check 9b: MatchEnd de $CODE2 con exactamente D, E y F: [$IDS2N]"
else
  bad "Check 9b: MatchEnd de $CODE2 raro (ids=[$IDS2N], faltan:$MISS2)"
fi
if [ -z "$COMMON" ]; then
  ok "Check 9c: los ids de ambas salas son disjuntos — las partidas NO se mezclaron"
else
  bad "Check 9c: ids compartidos entre salas (mezcla): [$COMMON]"
fi
# Consistencia intra-sala: B vio el mismo resultado que A; E y F, el de D.
IDSB=$(me_ids B); IDSE=$(me_ids E); IDSFS=$(me_ids F)
[ "$(echo $IDSB | tr ' ' '\n' | sort -u | tr '\n' ' ')" = "$IDS1N" ] \
  && ok "Check 9d: B registró el mismo resultado que A (misma partida)" \
  || bad "Check 9d: B y A vieron resultados distintos ([$IDSB] vs [$IDS1N])"
[ "$(echo $IDSE | tr ' ' '\n' | sort -u | tr '\n' ' ')" = "$IDS2N" ] \
  && [ "$(echo $IDSFS | tr ' ' '\n' | sort -u | tr '\n' ' ')" = "$IDS2N" ] \
  && ok "Check 9e: E y F registraron el mismo resultado que D (misma partida)" \
  || bad "Check 9e: E/F y D vieron resultados distintos ([$IDSE]/[$IDSFS] vs [$IDS2N])"

grep -q "sala $CODE1: partida terminó" "$WORK/server.log" \
  && grep -q "sala $CODE2: partida terminó" "$WORK/server.log" \
  && ok "Check 10: el servidor reportó el fin de las dos partidas" \
  || bad "Check 10: faltan «partida terminó» en el log: $(grep -c 'partida terminó' "$WORK/server.log") líneas"

# ======================================================================
# 11. Pantalla de fin de Ana (03-fin)
# ======================================================================
say "Captura de la pantalla de fin de Ana (GAME_OVER con revancha)"
sleep 1.5
shot "03-fin.png"
ocrfin=$(ocr "03-fin.png" 30 404 500 424)
glowfin=$(cnt "03-fin.png" "$GLOW" 30 30 404 500 424)
case "$(echo "$ocrfin" | tr 'A-Z' 'a-z')" in
  *revanch*)
    ok "Check 11: OCR lee «revancha» en la pantalla de fin ([$ocrfin], GLOW=$glowfin px)" ;;
  *)
    bad "Check 11: el OCR no leyó «revancha» (leyó: [$ocrfin], GLOW=$glowfin px)" ;;
esac

# ======================================================================
# 12. Revancha en vivo (D, E, F en modo rematch)
# ======================================================================
say "Revancha: D, E y F la pidieron al terminar — esperando el 2.º MatchStart de $CODE2"
wait_bot D '^REVANCHAS' 60 "la revancha arrancó en $CODE2" || exit 1
SEED1=$(first_seed D); SEED2=$(rev_seed D)
if [ -n "$SEED1" ] && [ -n "$SEED2" ] && [ "$SEED1" != "$SEED2" ]; then
  ok "Check 12a: revancha con semilla nueva ($SEED1 → $SEED2)"
else
  bad "Check 12a: semillas iguales o no legibles ($SEED1 → $SEED2)"
fi
wait_bot E '^REVANCHAS' 30 "E pidió la revancha" || true
wait_bot F '^REVANCHAS' 30 "F pidió la revancha" || true
# El servidor loguea el 2.º «partida empezó» justo después de enviar los
# MatchStart: un segundo de margen para que la línea exista al contar.
sleep 1
NR=$(grep -c "sala $CODE2: partida empezó" "$WORK/server.log")
if [ "$NR" = "2" ]; then
  ok "Check 12b: el servidor arrancó UNA SEGUNDA partida en $CODE2 ($NR «partida empezó»)"
else
  bad "Check 12b: se esperaban 2 «partida empezó» en $CODE2 (hay $NR)"
fi

say "Recorrido terminado. Capturas en $CAP"
[ "$FAIL" = "0" ] && ok "DoD fase 7 verificado en vivo" || bad "hay checks fallidos"
exit "$FAIL"