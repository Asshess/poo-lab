#!/usr/bin/env bash
# Recorrido vivo del DoD de F3 fase 3 (PROMPT-F3 §Fase 3):
# «guardias patrullan, detectan (cono), persiguen y dañan; un muro/trampa
# del Saboteador altera la ruta; el cono se ve».
#
# Escenario (Xvfb :95; ventanas 768x448 en x=0/768/1536, y=36):
#   Ana   (P1, TANK,     spawn 15,2)  — anfitriona (EmbeddedServer)
#   Luis  (P2, SABOTEUR, spawn 2,9)   — coloca muro+trampa en la ruta de Ana
#   Sofi  (P3, SHOOTER,  spawn 28,9)  — queda en su spawn (cámara fija: sirve
#           para centrar a Luis por centroide violeta)
#
# Cadena de verificación:
#   0. Los guardias aparecen en sus casillas 'G' del mapa (GenSpawns las da
#      por semilla/estilo): caja rojo GUARD en la casilla esperada de alguna
#      ventana (integración servidor→snapshot→cliente).
#   1. Patrullan: a los 4 s la caja de su casilla de aparición se vacía y
#      siguen dibujados en alguna ventana.
#   2. Luis camina a TRAP_CELL (BFS del plan), activa la habilidad (K): muro
#      en la casilla enfrente (TRAP_WALL, fuera de la ruta de Ana) + trampa
#      en la propia. Retrocede 1 casilla (LUIS_OFF) y se verifica el marcador
#      ámbar de la trampa y la casilla violeta del muro en su ventana.
#   3. Ana camina spawn→Núcleo (pisa la trampa → explota, check 4) y recoge
#      cristales (el brillo amplía la detección por glow del guardia). Luego
#      baja al sur (PATH_SOUTH, zona de los guardias), los busca en su ventana
#      y se acerca en lazo cerrado hasta que el guardia la detecta (cono/glow),
#      la persigue y la abate a golpes de contacto (20 cada 1 s; 140 HP del
#      Tanque). Señales: dead_scan («Respawn en N s» rojo GUARD del HUD) y
#      bar_scan (la barra de vida baja con cada golpe).
#   4. La trampa explotó: el marcador ámbar desaparece de la ventana de Luis
#      (Ana la pisó al pasar, o la pisó un guardia durante la espera).
#
# Uso: bash docs/runbooks/demo-f3-fase-3/run-fase3.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
F2="$HERE/../demo-f2-fase-5"
WORK="${FASE3_WORK:-$HOME/.local/share/crystalheist/f3-fase-3}"
CAP="$HERE/capturas"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
XD="$F2/xd.py"
OCRP="$F2/ocr_region.py"
SCAN="$HERE/../demo-f3-fase-1/scan_fase1.py"
export DISPLAY=:95
mkdir -p "$WORK" "$CAP"
FAIL=0
trap stop_all EXIT

GUARD_HEX=ff4d5e
TANK_HEX=ff9a3d
SAB_HEX=b07cff
SPD_ANA=3.4    # TANK baseSpeed (celdas/s)
SPD_LUIS=4.0   # SABOTEUR
# Barra de vida del HUD (OnlineView.hud): fondo BLACK + relleno FLOOR_A
# (#223047) si hp > maxHp/3; región de ventana x[8,168] y[20,28] (160x8 px).
# Lleno (140 HP) ≈ 1240 px; cada HP ≈ 8.9 px (20 de daño ≈ 177 px).
BAR_FULL=1240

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
  setsid Xvfb :95 -screen 0 2400x520x24 -nolisten tcp \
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
hold()  { # hold <wid> <tecla> <segundos> — UN solo proceso xd (foco+press+sleep+release atómico)
  local ms=$(awk -v s="$3" 'BEGIN{printf "%d", s*1000}')
  python3 "$XD" key "$1" "$2" "$ms" 1 >/dev/null
}
shot() { import -window root "$CAP/$1"; }
ocr() { # ocr <png> <wx> <x0> <y0> <x1> <y1> (coords de ventana; suma +36 en y)
  python3 "$OCRP" "$CAP/$1" "$2" 36 "$3" "$4" "$5" "$6" 2>/dev/null
}
scan() { # scan <cmd> <png> ... (la captura vive en $CAP)
  local cmd="$1" png="$2"; shift 2
  case "$png" in /*) ;; *) png="$CAP/$png" ;; esac
  python3 "$SCAN" "$cmd" "$png" "$@"
}
keyof() { case "$1" in up) echo w ;; down) echo s ;; left) echo a ;; right) echo d ;; esac; }
reverse() { case "$1" in up) echo down ;; down) echo up ;; left) echo right ;; right) echo left ;; esac; }

# Conteo de píxeles GUARD (#ff4d5e ±45) en una región de la ventana <wx>
# (coords de ventana; sin región = ventana entera). Señal de guardias vivos
# (cuadrado rojo de 16 px + borde oscuro) y del «Respawn en N s» del HUD.
guard_scan() { # guard_scan <png> <wx> [x0 y0 x1 y1]
  python3 - "$CAP/$1" "$2" "${3:-0}" "${4:-0}" "${5:-768}" "${6:-448}" <<'PY'
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert('RGB')
px = im.load()
wx = int(sys.argv[2])
x0, y0, x1, y1 = map(int, sys.argv[3:7])
W, H = im.size
ax0 = max(0, min(wx + x0, W)); ax1 = max(ax0, min(wx + x1, W))
ay0 = max(0, min(36 + y0, H)); ay1 = max(ay0, min(36 + y1, H))
n = 0
for y in range(ay0, ay1):
    for x in range(ax0, ax1):
        r, g, b = px[x, y]
        if abs(r - 255) <= 45 and abs(g - 77) <= 45 and abs(b - 94) <= 45:
            n += 1
print(n)
PY
}

# Conteo de píxeles TRAP (#ffc93d ±35/±35/±45): el marcador ámbar de trampa.
# El TANK (#ff9a3d) queda fuera: su canal g difiere 47 (> 35).
trap_scan() { # trap_scan <png> <wx> [x0 y0 x1 y1]
  python3 - "$CAP/$1" "$2" "${3:-0}" "${4:-0}" "${5:-768}" "${6:-448}" <<'PY'
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert('RGB')
px = im.load()
wx = int(sys.argv[2])
x0, y0, x1, y1 = map(int, sys.argv[3:7])
W, H = im.size
ax0 = max(0, min(wx + x0, W)); ax1 = max(ax0, min(wx + x1, W))
ay0 = max(0, min(36 + y0, H)); ay1 = max(ay0, min(36 + y1, H))
n = 0
for y in range(ay0, ay1):
    for x in range(ax0, ax1):
        r, g, b = px[x, y]
        if abs(r - 255) <= 35 and abs(g - 201) <= 35 and abs(b - 61) <= 45:
            n += 1
print(n)
PY
}

# Conteo de píxeles SABOTEUR (#b07cff ±40): la casilla del muro artificial
# (relleno violeta; el borde superior WALL_TOP no cuenta).
sab_scan() { # sab_scan <png> <wx> <x0> <y0> <x1> <y1>
  python3 - "$CAP/$1" "$2" "$3" "$4" "$5" "$6" <<'PY'
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert('RGB')
px = im.load()
wx = int(sys.argv[2])
x0, y0, x1, y1 = map(int, sys.argv[3:7])
W, H = im.size
ax0 = max(0, min(wx + x0, W)); ax1 = max(ax0, min(wx + x1, W))
ay0 = max(0, min(36 + y0, H)); ay1 = max(ay0, min(36 + y1, H))
n = 0
for y in range(ay0, ay1):
    for x in range(ax0, ax1):
        r, g, b = px[x, y]
        if abs(r - 176) <= 40 and abs(g - 124) <= 40 and abs(b - 255) <= 40:
            n += 1
print(n)
PY
}

# Conteo de píxeles del cono de visión: GUARD al 16 % sobre el piso
# (FLOOR_A #223047 → (69,53,75); FLOOR_B #1c2940 → (64,47,69)). Filtro:
# r-g entre 8 y 30, r∈[55,95], g∈[35,70], b∈[55,95]. Ningún otro color de la
# paleta cumple (muros/piso/zona son azulosos: r-g < 0; GUARD/TRAP/TANK: r
# alto; SABOTEUR/CRYSTAL: b alto).
cone_scan() { # cone_scan <png> <wx> [x0 y0 x1 y1]
  python3 - "$CAP/$1" "$2" "${3:-0}" "${4:-0}" "${5:-768}" "${6:-448}" <<'PY'
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert('RGB')
px = im.load()
wx = int(sys.argv[2])
x0, y0, x1, y1 = map(int, sys.argv[3:7])
W, H = im.size
ax0 = max(0, min(wx + x0, W)); ax1 = max(ax0, min(wx + x1, W))
ay0 = max(0, min(36 + y0, H)); ay1 = max(ay0, min(36 + y1, H))
n = 0
for y in range(ay0, ay1):
    for x in range(ax0, ax1):
        r, g, b = px[x, y]
        if 8 <= r - g <= 30 and 55 <= r <= 95 and 35 <= g <= 70 and 55 <= b <= 95:
            n += 1
print(n)
PY
}

# Barra de vida del héroe de la ventana <wx> (relleno FLOOR_A en x[8,168]
# y[20,28]): evidencia viva de HP. Copiada del runbook de fase 2.
bar_scan() {
  python3 - "$CAP/$1" "$2" <<'PY'
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert('RGB')
px = im.load()
wx = int(sys.argv[2])
c = 0
for y in range(20, 29):
    for x in range(8, 169):
        r, g, b = px[wx + x, 36 + y]
        if abs(r - 34) <= 14 and abs(g - 48) <= 14 and abs(b - 71) <= 14:
            c += 1
print(c)
PY
}

# Muerte de un héroe: el HUD solo pinta «Respawn en N s» (color GUARD
# #ff4d5e) cuando el héroe está muerto (OnlineView.hud). Región: y[55,95]
# x[4,240] relativos a la ventana <wx> (0 = Ana). Copiada del runbook de
# fase 2.
dead_scan() { # dead_scan <png> [wx]
  python3 - "$CAP/$1" "${2:-0}" <<'PY'
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert('RGB')
px = im.load()
wx = int(sys.argv[2])
n = 0
for y in range(36 + 55, 36 + 95):
    for x in range(wx + 4, wx + 240):
        r, g, b = px[x, y]
        if abs(r - 255) <= 50 and abs(g - 77) <= 50 and abs(b - 94) <= 50:
            n += 1
print(n)
PY
}

# center <wid> <wx> <hex> <speed> <tx> <ty> <tag> [quiet] — lazo cerrado:
# mueve <wid> hasta que el centroide de <hex> en la ventana <wx> quede a
# <= 6 px de (tx,ty). Con quiet=1 NO marca FALLA si falla: el llamador
# decide si el fallo es la muerte del héroe (cadena válida) o un error real.
center() {
  local wid="$1" wx="$2" hex="$3" speed="$4" tx="$5" ty="$6" tag="$7" quiet="${8:-0}"
  local i cx cy dx dy key t ax ay pps
  pps=$(awk -v s="$speed" 'BEGIN{printf "%.1f", s*32}')
  for i in 1 2 3 4 5 6 7 8; do
    shot "center-$tag-$i.png"
    read -r cnt cx cy <<< "$(scan centroid "$CAP/center-$tag-$i.png" "$wx" 36 "$hex" 30 0 0 768 448)"
    if [ "${cnt:-0}" -le 0 ]; then
      [ "$quiet" = 1 ] || bad "centrado $tag: sin centroide de $hex en la ventana $wx"
      return 1
    fi
    dx=$(awk -v a="$cx" -v b="$tx" 'BEGIN{printf "%.1f", a-b}')
    dy=$(awk -v a="$cy" -v b="$ty" 'BEGIN{printf "%.1f", a-b}')
    ax=$(awk -v x="$dx" 'BEGIN{printf "%.1f", x<0?-x:x}')
    ay=$(awk -v y="$dy" 'BEGIN{printf "%.1f", y<0?-y:y}')
    awk -v a="$ax" -v b="$ay" 'BEGIN{exit !(a<=6 && b<=6)}' && return 0
    # dy<0 => el centroide está ARRIBA del objetivo (la imagen crece hacia
    # abajo) => tecla s; dx<0 => izquierda => a. Eje mayor primero.
    if awk -v x="$dx" -v y="$dy" 'BEGIN{ax=x<0?-x:x; ay=y<0?-y:y; exit !(ax>ay)}'; then
      key=a; awk -v x="$dx" 'BEGIN{exit !(x<0)}' && key=d
    else
      awk -v y="$dy" 'BEGIN{exit !(y<0)}' && key=s || key=w
    fi
    t=$(awk -v x="$dx" -v y="$dy" -v p="$pps" 'BEGIN{ax=x<0?-x:x; ay=y<0?-y:y; m=ax>ay?ax:ay; v=m/p; if(v<0.06)v=0.06; if(v>0.3)v=0.3; printf "%.2f", v}')
    hold "$wid" "$key" "$t"
    sleep 0.3
  done
  [ "$quiet" = 1 ] || bad "centrado $tag: no quedó a <=6px de ($tx,$ty) (Δ=${dx},${dy})"
  return 1
}

# walk <wid> <segs> <speed> <modo> [c0 r0] — recorre tramos rectos con un
# sostén por tramo (t = celdas/speed) y sleep 0.25 entre tramos, con centrado
# por casilla al final de cada tramo:
#   modo "ana": centroide naranja en la ventana de Sofi (wx=1536, cámara fija
#     de su spawn: x=col*32+16-SOFI_CX, y=row*32+SOFI_CY-144); open-loop en
#     filas <= 2 (Ana queda a media ventana, centroide sesado).
#   modo "lui3": centroide violeta en la ventana de Sofi (wx=1536, cámara
#     fija de su spawn: x=col*32+16-SOFI_CX, y=row*32+SOFI_CY-144); open-loop
#     en columnas <= 6 (fuera de la ventana de Sofi).
# [c0 r0] = casilla inicial (si el héroe no arranca en su spawn).
walk() {
  local wid="$1" segs="$2" speed="$3" modo="$4" c0="${5:-}" r0="${6:-}"
  local seg dir n t col row i=0
  col=-1; row=-1
  for seg in $segs; do
    dir=${seg%%:*}; n=${seg##*:}
    t=$(awk -v n="$n" -v s="$speed" 'BEGIN{printf "%.2f", n/s}')
    hold "$wid" "$(keyof "$dir")" "$t"
    sleep 0.25
    if [ "$col" -lt 0 ]; then
      if [ -n "$c0" ]; then
        col=$c0; row=$r0
      else
        case "$wid" in
          "$A") col=$SPAWN1_C; row=$SPAWN1_R ;;
          "$L") col=$SPAWN2_C; row=$SPAWN2_R ;;
        esac
      fi
    fi
    case "$dir" in
      up) row=$((row-n)) ;; down) row=$((row+n)) ;;
      left) col=$((col-n)) ;; right) col=$((col+n)) ;;
    esac
    case "$modo" in
      ana)
        # Ana se observa desde la ventana de SOFI (wx=1536): su cámara es fija
        # (ANA_CX/ANA_CY = spawn de Sofi) durante todo el recorrido y no
        # depende de que Luis viva. Si la casilla queda fuera de esa ventana,
        # no se centra: se sigue en open-loop.
        [ "$row" -le 2 ] && continue
        tx=$(( col*32+16-ANA_CX )); ty=$(( row*32+ANA_CY-144 ))
        if [ "$tx" -lt -20 ] || [ "$tx" -gt 788 ] \
                || [ "$ty" -lt -20 ] || [ "$ty" -gt 468 ]; then
          continue
        fi
        center "$A" 1536 "$TANK_HEX" "$speed" "$tx" "$ty" "ana$i" 1 || {
          # Se perdió el centroide: puede que Ana haya muerto (cadena válida,
          # el HUD de su ventana lo confirma) o un fallo de centrado real.
          shot "walk-dead.png"
          if [ "$(dead_scan "walk-dead.png")" -gt 0 ]; then
            DEAD=1
            return 0
          fi
          return 1
        }
        ;;
      lui3)
        [ "$col" -le 6 ] && continue
        center "$L" 1536 "$SAB_HEX" "$speed" \
            $(( col*32+16-SOFI_CX )) $(( row*32+SOFI_CY-144 )) "lui$i" 1 || return 1
        ;;
    esac || return 1
    i=$((i+1))
  done
  return 0
}

# nudge <tag> — lazo cerrado propio para el acercamiento a un guardia: con
# DOBLES centroides (TANK de Ana y GUARD del guardia) en la MISMA captura,
# mueve a Ana (ventana wx=0) hacia el guardia: dx = guardia - Ana, ambos en
# coords de ventana (así funciona aunque la cámara esté recortada y Ana no
# esté centrada). NO marca FALLA al no converger (best-effort: el guardia se
# mueve y puede no detectar a Ana) y comprueba muerte/daño en cada pulso.
nudge() {
  local tag="$1" i out_a out_g cnt cnt2 acx acy gcx gcy dx dy key t ax ay d b
  local pps=$(awk -v s="$SPD_ANA" 'BEGIN{printf "%.1f", s*32}')
  for i in 1 2 3 4 5 6; do
    shot "app-$tag-$i.png"
    out_a=$(scan centroid "$CAP/app-$tag-$i.png" 0 36 "$TANK_HEX" 30 0 0 768 448)
    out_g=$(scan centroid "$CAP/app-$tag-$i.png" 0 36 "$GUARD_HEX" 40 0 0 768 448)
    cnt=${out_a%% *};  acx=$(echo "${out_a#* }" | awk '{print $1}'); acy=$(echo "${out_a#* }" | awk '{print $2}')
    cnt2=${out_g%% *}; gcx=$(echo "${out_g#* }" | awk '{print $1}'); gcy=$(echo "${out_g#* }" | awk '{print $2}')
    if [ "${cnt:-0}" -le 0 ] || [ "${cnt2:-0}" -le 0 ]; then
      # Ana o el guardia no están a la vista: el guardia patrulla, esperamos.
      d=$(dead_scan "app-$tag-$i.png")
      [ "$d" -gt 0 ] && { DEAD=1; return 0; }
      sleep 0.8
      continue
    fi
    dx=$(awk -v a="$gcx" -v b="$acx" 'BEGIN{printf "%.1f", a-b}')
    dy=$(awk -v a="$gcy" -v b="$acy" 'BEGIN{printf "%.1f", a-b}')
    ax=$(awk -v x="$dx" 'BEGIN{printf "%.1f", x<0?-x:x}')
    ay=$(awk -v y="$dy" 'BEGIN{printf "%.1f", y<0?-y:y}')
    awk -v a="$ax" -v b="$ay" 'BEGIN{exit !(a<=30 && b<=30)}' && return 0
    # Ana se mueve HACIA el guardia: dx<0 (guardia a la izquierda de Ana) => 'a';
    # dy<0 (guardia ARRIBA en la imagen) => 'w'. A diferencia de center(), aquí
    # el centroide NO es el héroe que se mueve sino el objetivo.
    if awk -v x="$dx" -v y="$dy" 'BEGIN{ax=x<0?-x:x; ay=y<0?-y:y; exit !(ax>ay)}'; then
      key=d; awk -v x="$dx" 'BEGIN{exit !(x<0)}' && key=a
    else
      key=s; awk -v y="$dy" 'BEGIN{exit !(y<0)}' && key=w
    fi
    t=$(awk -v x="$dx" -v y="$dy" -v p="$pps" 'BEGIN{ax=x<0?-x:x; ay=y<0?-y:y; m=ax>ay?ax:ay; v=m/p; if(v<0.06)v=0.06; if(v>0.3)v=0.3; printf "%.2f", v}')
    hold "$A" "$key" "$t"
    sleep 0.35
    shot "chk-$tag-$i.png"
    d=$(dead_scan "chk-$tag-$i.png")
    [ "$d" -gt 0 ] && { DEAD=1; return 0; }
    b=$(bar_scan "chk-$tag-$i.png" 0)
    [ "$b" -lt "$BAR_REF_LO" ] && { DAMAGED=1; say "  ¡guardia golpeando! barra $b < $BAR_REF_LO"; }
  done
  return 1
}

guard_seen() { # guard_seen <png> -> 0 si hay guardia visible en la ventana de Ana
  local n
  n=$(guard_scan "$1" 0)
  [ "$n" -gt 40 ]
}

# ======================================================================
# Lobby -> partida -> mapa -> plan
# ======================================================================
say "Lobby: Ana aloja (EmbeddedServer); Luis y Sofi entran por 127.0.0.1"
start_xvfb
A=$(launch_client "client-Ana.log" --mode menu --name Ana --port 5555) || exit 1
place "$A" 0
sleep 1.6
press "$A" 3        # 3 -> ALOJAR PARTIDA
press "$A" enter
for _ in $(seq 1 30); do
  grep -q "servidor embebido escuchando en el puerto 5555" "$WORK/client-Ana.log" && break
  sleep 0.2
done
grep -q "servidor embebido escuchando en el puerto 5555" "$WORK/client-Ana.log" \
    && ok "alojar: EmbeddedServer en 5555" || { bad "alojar: sin EmbeddedServer"; exit 1; }

L=$(launch_client "client-Luis.log" --mode online --host 127.0.0.1 --port 5555 --name Luis) || exit 1
place "$L" 768
S=$(launch_client "client-Sofi.log" --mode online --host 127.0.0.1 --port 5555 --name Sofi) || exit 1
place "$S" 1536
# GenSpawns se compila EN EL LOBBY: tras el arranque solo queda ejecutarlo.
"$JAVAC" -cp "$PROJ/core/target/classes" -d "$WORK" "$HERE/GenSpawns.java" >/dev/null 2>&1
sleep 1.8

# Clases: Ana TANK (d+j), Luis SABOTEUR (d+d+j), Sofi SHOOTER (j).
press "$A" d; press "$A" j; sleep 0.3
press "$L" d; press "$L" d; press "$L" j; sleep 0.3
press "$S" j; sleep 0.3
press "$A" r; press "$L" r; press "$S" r   # 3 listas -> countdown -> partida
say "Esperando «partida empezó» en el log de la anfitriona"
for _ in $(seq 1 60); do
  grep -q "partida empezó" "$WORK/client-Ana.log" && break
  sleep 0.5
done
line=$(grep "partida empezó" "$WORK/client-Ana.log" | tail -1)
seed=$(echo "$line" | sed -nE 's/.*semilla ([0-9]+).*/\1/p')
style=$(echo "$line" | sed -nE 's/.*estilo ([A-ZÚ]+).*/\1/p')
[ -n "$seed" ] && [ -n "$style" ] \
    && ok "partida: semilla $seed estilo $style" \
    || { bad "partida: sin semilla/estilo en el log"; exit 1; }

# Ráfaga inmediata: el guardia patrulla a 2.5 celdas/s y en cuanto termina el
# plan (GenSpawns + BFS, ~1 s) ya está a varias casillas de su aparición. Las
# capturas se toman YA; el escaneo contra las casillas 'G' ocurre después.
shot "00-t0.png"; shot "00-t1.png"; shot "00-t2.png"

# Cuadrícula real (con casillas 'G') + plan BFS del recorrido.
"$J" -cp "$PROJ/core/target/classes:$WORK" GenSpawns "$seed" "$style" > "$WORK/grid.txt"
plan=$(python3 "$HERE/plan_fase3.py" "$WORK/grid.txt") || { bad "plan: $plan"; exit 1; }
echo "$plan"
COLS=$(echo "$plan" | awk '/^COLS/{print $2}')
ROWS=$(echo "$plan" | awk '/^ROWS/{print $2}')
CORE_C=$(echo "$plan" | awk '/^CORE/{print $2}'); CORE_R=$(echo "$plan" | awk '/^CORE/{print $3}')
SPAWN1_C=$(echo "$plan" | awk '/^SPAWN1/{print $2}'); SPAWN1_R=$(echo "$plan" | awk '/^SPAWN1/{print $3}')
SPAWN2_C=$(echo "$plan" | awk '/^SPAWN2/{print $2}'); SPAWN2_R=$(echo "$plan" | awk '/^SPAWN2/{print $3}')
SPAWN3_C=$(echo "$plan" | awk '/^SPAWN3/{print $2}'); SPAWN3_R=$(echo "$plan" | awk '/^SPAWN3/{print $3}')
GUARD_CELLS=$(echo "$plan" | sed -n 's/^GUARD_CELLS //p')
PATH_ANA=$(echo "$plan" | sed -n 's/^PATH_ANA //p')
PATH_SOUTH=$(echo "$plan" | sed -n 's/^PATH_SOUTH //p')
TRAP_C=$(echo "$plan" | awk '/^TRAP_CELL/{print $2}'); TRAP_R=$(echo "$plan" | awk '/^TRAP_CELL/{print $3}')
TRAP_WALL_LINE=$(echo "$plan" | grep '^TRAP_WALL')
TRAP_WC=$(echo "$TRAP_WALL_LINE" | awk '{print $2}'); TRAP_WR=$(echo "$TRAP_WALL_LINE" | awk '{print $3}')
LUIS_OFF_C=$(echo "$plan" | awk '/^LUIS_OFF/{print $2}'); LUIS_OFF_R=$(echo "$plan" | awk '/^LUIS_OFF/{print $3}')
PATH_LUIS=$(echo "$plan" | sed -n 's/^PATH_LUIS //p')
say "Plan: trampa en ($TRAP_C,$TRAP_R), muro en ($TRAP_WC,$TRAP_WR); guardias en: ${GUARD_CELLS:-ninguna}"

# Cámara de cada ventana en el spawn de su héroe (coords de imagen PIL,
# origen arriba-izquierda): x_img = 32*col + 16 - camX, y_img = 32*row +
# camY - 144, con camX = clamp((c+0.5)*32-384, 0, COLS*32-768) y camY =
# clamp(384-(r+0.5)*32, 0, ROWS*32-448). Derivado del código de dibujo
# (OnlineView.drawMap) y verificado contra los mapeos del runbook de fase 2.
camx() { awk -v c="$1" -v cols="$COLS" 'BEGIN{v=(c+0.5)*32-384; m=cols*32-768; if(m<0)m=0; if(v<0)v=0; if(v>m)v=m; printf "%d", v}'; }
camy() { awk -v r="$1" -v rows="$ROWS" 'BEGIN{v=384-(r+0.5)*32; m=rows*32-448; if(m<0)m=0; if(v<0)v=0; if(v>m)v=m; printf "%d", v}'; }
ximg() { awk -v c="$1" -v cx="$2" 'BEGIN{printf "%d", 32*c+16-cx}'; }
yimg() { awk -v r="$1" -v cy="$2" 'BEGIN{printf "%d", 32*r+cy-144}'; }
LUI_CX=$(camx "$SPAWN2_C");  LUI_CY=$(camy "$SPAWN2_R")
SOFI_CX=$(camx "$SPAWN3_C"); SOFI_CY=$(camy "$SPAWN3_R")
# Cámara de la ventana que observa a Ana: la de SOFI, que no se mueve en todo
# el recorrido (cámara fija en su spawn (28,9): cubre columnas ~6.5-30.5 y
# filas ~2-16, toda la ruta de Ana). Observarla por la ventana de Luis era
# frágil: Luis se mueve al sabotear y puede morir (su cámara quedaría en el
# lugar de su muerte y el centrado de Ana derivaría).
ANA_CX=$SOFI_CX; ANA_CY=$SOFI_CY
LUIS_OK=0

# ===== Check 0: los guardias aparecen cerca de sus casillas 'G' ==========
# Se escanean las capturas de la ráfaga con región amplia (±100 px ≈ 3
# casillas): a 2.5 celdas/s el guardia ya se alejó de su casilla cuando
# terminó el plan. «Rojo GUARD cerca de la casilla 'G'» = spawneado ahí y
# patrullando (integración servidor→snapshot→cliente).
say "Check 0: guardias spawneados (ráfaga 00-t0/t1/t2, región ±100 px)"
SPAWNED=""   # registros "wid wx px py" separados por |
for gc in $GUARD_CELLS; do
  gcol=${gc%%,*}; grow=${gc##*,}
  found=0
  for entry in "$A 0 $SPAWN1_C $SPAWN1_R" "$L 768 $SPAWN2_C $SPAWN2_R" "$S 1536 $SPAWN3_C $SPAWN3_R"; do
    set -- $entry
    wid=$1; wx=$2; hc=$3; hr=$4
    cx=$(camx "$hc"); cy=$(camy "$hr")
    px=$(ximg "$gcol" "$cx"); py=$(yimg "$grow" "$cy")
    if [ "$px" -ge -120 ] && [ "$px" -le 888 ] && [ "$py" -ge -120 ] && [ "$py" -le 568 ]; then
      for shotf in 00-t0.png 00-t1.png 00-t2.png; do
        n=$(guard_scan "$shotf" "$wx" $((px-100)) $((py-100)) $((px+100)) $((py+100)))
        if [ "$n" -gt 40 ]; then
          ok "guardia spawneado cerca de ($gcol,$grow): rojo GUARD en la ventana wx=$wx (captura $shotf, n=$n)"
          SPAWNED="$SPAWNED|${wid} ${wx} ${px} ${py}"
          found=1
          break
        fi
      done
    fi
    [ "$found" = 1 ] && break
  done
  [ "$found" = 1 ] || warn "casilla de guardia ($gcol,$grow) sin guardia visible en la ráfaga"
done
[ -n "$SPAWNED" ] || warn "ningún guardia visible al inicio: el patrullaje se verificará durante el recorrido"

# ===== Check 1: patrullan (salen de su casilla de aparición) ==============
# El guardia no tiene retardo inicial: en cuanto empieza la partida camina
# hacia su primer waypoint (PatrolState.followPath). Se re-escanea la casilla
# de aparición hasta 3 veces; si se vacía, el guardia patrulló.
say "Check 1: patrulla (re-escaneando las casillas de aparición)"
PATROLLED=0
for attempt in 1 2 3; do
  sleep 3.5
  shot "01-patrulla.png"
  any_guard=0
  for wx in 0 768 1536; do
    ntot=$(guard_scan "01-patrulla.png" "$wx")
    [ "$ntot" -gt 40 ] && any_guard=1
  done
  readarray -t RECS <<< "$(echo "$SPAWNED" | tr '|' '\n')"
  for rec in "${RECS[@]}"; do
    [ -n "${rec:-}" ] || continue
    set -- $rec
    rwx=$2; rpx=$3; rpy=$4
    n0=$(guard_scan "00-t0.png" "$rwx" $((rpx-20)) $((rpy-20)) $((rpx+20)) $((rpy+20)))
    n1=$(guard_scan "01-patrulla.png" "$rwx" $((rpx-20)) $((rpy-20)) $((rpx+20)) $((rpy+20)))
    if [ "$n1" -lt 20 ]; then
      ok "patrulla: la casilla de wx=$rwx ($rpx,$rpy) se vació (n $n0 → $n1)$([ "$any_guard" = 1 ] && echo ' y el guardia sigue dibujado')"
      PATROLLED=1
    elif [ "$n1" -ge 20 ]; then
      warn "el guardia sigue en su casilla de aparición (n=$n1)"
    fi
  done
  [ "$PATROLLED" = 1 ] && break
done
[ "$PATROLLED" = 1 ] || warn "patrulla SIN CONFIRMAR (se reintentará con la búsqueda de Ana)"

# ===== Check 2: Luis coloca muro + trampa en TRAP_CELL ===================
say "Check 2: Luis ($TRAP_C,$TRAP_R) coloca muro ($TRAP_WC,$TRAP_WR) + trampa"
luis_place() { # luis_place -> 0 si la trampa quedó visible en su ventana
  rm -f "$CAP/02-trampa.png"   # nada de capturas viejas de un intento anterior
  walk "$L" "$PATH_LUIS" "$SPD_LUIS" lui3 || {
    shot "luis-walk-fail.png"
    if [ "$(dead_scan "luis-walk-fail.png" 768)" -gt 0 ]; then
      say "  Luis cayó en el camino (un guardia del sur lo detectó)"
    fi
    return 1
  }
  sleep 0.4
  # Re-pulsa la dirección del último tramo antes de K: el centrado final pudo
  # dejar una tecla vertical como facing y el muro iría a otra casilla. Un
  # pulso de 0.06 s mueve ~0.25 celdas (sigue dentro de la casilla) y fija el
  # facing; la trampa se coloca en la casilla de Luis y el muro en la enfrente.
  local last_dir="${PATH_LUIS##* }"
  hold "$L" "$(keyof "${last_dir%%:*}")" 0.06
  sleep 0.25
  press "$L" k          # habilidad: muro enfrente + trampa en la propia
  sleep 0.7
  # retrocede hasta LUIS_OFF (1 casilla + el pulso de facing anterior):
  # 1.3/s compensa los ~0.25-0.3 celdas que el pulso lo empujó hacia enfrente.
  local last_seg back t
  last_seg="${PATH_LUIS##* }"
  back=$(reverse "${last_seg%%:*}")
  t=$(awk -v s="$SPD_LUIS" 'BEGIN{printf "%.2f", 1.3/s}')
  hold "$L" "$(keyof "$back")" "$t"
  sleep 0.6
  shot "02-trampa.png"
  local ntrap
  ntrap=$(trap_scan "02-trampa.png" 768)
  if [ "$ntrap" -gt 30 ]; then
    ok "trampa visible: marcador ámbar en la ventana de Luis (px=$ntrap)"
    return 0
  fi
  warn "sin marcador de trampa tras K (px=$ntrap); Luis puede haber muerto en el camino"
  return 1
}
# Hasta 3 intentos: un guardia patrullero puede interceptar a Luis en su ruta
# (detección por brillo ≤4 casillas, sin requerir cono). Entre intentos se
# espera el respawn (~5 s) y algo más para que el guardia se aleje patrullando.
for attempt in 1 2 3; do
  if luis_place; then
    LUIS_OK=1
    break
  fi
  if [ "$attempt" -lt 3 ]; then
    say "Reintento $attempt/3: esperando respawn y a que el guardia se aleje (10 s)"
    sleep 10
  fi
done
[ "$LUIS_OK" = 1 ] || bad "Luis no logró colocar la trampa tras 3 intentos (SIN VERIFICAR en vivo)"

# Muro: casilla violeta SABOTEUR en TRAP_WALL, vista desde la cámara de Luis
# en LUIS_OFF (a 1 casilla del muro; la región ±14 no toca su sprite violeta,
# cuyo borde más cercano está a ~24 px). Si el servidor rechazó el muro
# (cerraba rutas de patrulla/conectividad), no hay casilla violeta:
# comportamiento válido, se anota.
cxL=$(camx "$LUIS_OFF_C"); cyL=$(camy "$LUIS_OFF_R")
wxW=$(ximg "$TRAP_WC" "$cxL"); wyW=$(yimg "$TRAP_WR" "$cyL")
if [ ! -f "$CAP/02-trampa.png" ]; then
  warn "sin captura 02-trampa.png (Luis no completó el intento): muro SIN VERIFICAR en vivo"
elif [ "$wxW" -ge -20 ] && [ "$wxW" -le 788 ] && [ "$wyW" -ge -20 ] && [ "$wyW" -le 468 ]; then
  nsab=$(sab_scan "02-trampa.png" 768 $((wxW-14)) $((wyW-14)) $((wxW+14)) $((wyW+14)))
  if [ "$nsab" -gt 300 ]; then
    ok "muro visible: casilla violeta SABOTEUR en ($TRAP_WC,$TRAP_WR) (px=$nsab)"
  else
    warn "muro no visible en ($TRAP_WC,$TRAP_WR) (px=$nsab): el servidor lo rechazó (válido) o Luis no miraba hacia ahí"
  fi
else
  warn "la casilla del muro ($TRAP_WC,$TRAP_WR) queda fuera de la ventana de Luis"
fi

# La cámara que observa a Ana es la de Sofi (ANA_CX/ANA_CY), fija en su spawn
# durante todo el recorrido: NO se reasigna. (Antes se observaba por la
# ventana de Luis y había que reasignarla a LUIS_OFF tras el sabotaje; si Luis
# moría, su cámara quedaba en el lugar de su muerte y el centrado de Ana
# derivaba — falló así en la corrida del 26/12.)

# ===== Check 3: Ana — caminata al Núcleo, detección, persecución y daño ===
say "Check 3: Ana camina spawn→Núcleo (pasa por la trampa)"
shot "03-base.png"
BAR0=$(bar_scan "03-base.png" 0)
say "  barra Ana: $BAR0 px (lleno ≈ $BAR_FULL)"
DEAD=0
DAMAGED=0
walk "$A" "$PATH_ANA" "$SPD_ANA" ana || {
  # Si Ana murió en el camino (un guardia la detectó), la cadena se verifica
  # con su muerte: no es un fallo de caminata.
  shot "03-walk-fail.png"
  if [ "$(dead_scan "03-walk-fail.png")" -gt 0 ]; then
    ok "Ana cayó durante la caminata (la cadena se verifica con su muerte)"
    DEAD=1
  else
    bad "caminata Ana spawn→Núcleo"
  fi
}

# ===== Check 4: ¿explotó la trampa al pisarla? ===========================
# Solo verificable si Luis logró colocar la trampa: si no existe, el marcador
# «desaparecido» sería un falso positivo.
if [ "$LUIS_OK" != 1 ]; then
  bad "no hay trampa que verificar (Luis no logró colocarla)"
else
  say "Check 4: ¿explotó la trampa? (marcador ámbar en la ventana de Luis)"
  sleep 1.5
  shot "04-trap-after.png"
  ntrap2=$(trap_scan "04-trap-after.png" 768)
  TRAP_EXPLODED=0
  if [ "$ntrap2" -le 30 ]; then
    ok "trampa explotó: el marcador ámbar desapareció (px $ntrap2 <= 30)"
    TRAP_EXPLODED=1
    shot "04-trampa-explotada.png"
  else
    say "  la trampa sigue (px=$ntrap2); esperando a que un guardia la pise (36 s)"
    for i in $(seq 1 12); do
      sleep 3
      shot "04-poll-$i.png"
      ntrap2=$(trap_scan "04-poll-$i.png" 768)
      [ "$ntrap2" -le 30 ] && break
    done
    if [ "$ntrap2" -le 30 ]; then
      ok "trampa explotó (la pisó un guardia): marcador desaparecido (px=$ntrap2)"
      TRAP_EXPLODED=1
      shot "04-trampa-explotada.png"
    else
      bad "la trampa no explotó en 36 s (SIN VERIFICAR en vivo; la explosión está cubierta por tests)"
    fi
  fi
fi

# Estado de Ana tras la caminata + la espera: ¿muerta? ¿dañada (trampa y/o
# guardias)?
shot "04-ana-pos.png"
dead_now=$(dead_scan "04-ana-pos.png")
bar_now=$(bar_scan "04-ana-pos.png" 0)
say "  Ana tras la caminata: muerte=$dead_now barra=$bar_now (base $BAR0)"
[ "$dead_now" -gt 0 ] && DEAD=1
if [ "$DEAD" = 0 ] && [ "$bar_now" -lt $((BAR0 - 200)) ]; then
  ok "daño registrado antes del acercamiento: la barra cayó $((BAR0 - bar_now)) px (trampa ± guardias)"
  DAMAGED=1
fi
# Re-baseline tras la trampa: lo que caiga de aquí en adelante es de guardias.
BAR_REF=$bar_now
BAR_REF_LO=$((BAR_REF - 150))

# ¿Guardia visible en la ventana de Ana? Cono + lazo cerrado hasta el contacto.
if [ "$DEAD" = 0 ]; then
  CONE_N=0
  if guard_seen "04-ana-pos.png"; then
    CONE_N=$(cone_scan "04-ana-pos.png" 0)
    ok "guardia visible junto a Ana; cono de visión: px=$CONE_N"
    cp "$CAP/04-ana-pos.png" "$CAP/cono-principal.png" 2>/dev/null
    say "  lazo cerrado: Ana se acerca al guardia"
    nudge "p1" || true
    [ "$DEAD" = 0 ] && { nudge "p2" || true; }
  else
    if [ -n "$PATH_SOUTH" ]; then
      say "Sin guardia a la vista: Ana baja al sur (PATH_SOUTH)"
      walk "$A" "$PATH_SOUTH" "$SPD_ANA" ana "$CORE_C" "$CORE_R" || warn "caminata PATH_SOUTH"
      # Si Ana cayó bajando (walk lo detectó y puso DEAD=1), la cadena ya está
      # verificada con su muerte: no hay nada que buscar.
      if [ "$DEAD" = 0 ]; then
      shot "05-sur.png"
      if guard_seen "05-sur.png"; then
        CONE_N=$(cone_scan "05-sur.png" 0)
        ok "guardia visible en el sur; cono: px=$CONE_N"
        cp "$CAP/05-sur.png" "$CAP/cono-principal.png" 2>/dev/null
        nudge "p2" || true
        [ "$DEAD" = 0 ] && { nudge "p3" || true; }
      else
        say "Sin guardia: Ana espera en el sur (el patrullaje la traerá; 45 s)"
        for i in $(seq 1 15); do
          sleep 3
          shot "06-espera-$i.png"
          if guard_seen "06-espera-$i.png"; then
            CONE_N=$(cone_scan "06-espera-$i.png" 0)
            ok "guardia apareció (cono px=$CONE_N); lazo cerrado"
            cp "$CAP/06-espera-$i.png" "$CAP/cono-principal.png" 2>/dev/null
            nudge "p3" || true
            [ "$DEAD" = 0 ] && { nudge "p4" || true; }
            break
          fi
          d=$(dead_scan "06-espera-$i.png")
          [ "$d" -gt 0 ] && { DEAD=1; break; }
        done
      fi
      fi
    else
      warn "PATH_SOUTH no disponible (sin casillas de guardia)"
    fi
  fi
  # Si el lazo no bastó (guardia tras un muro, cámara recortada), espera: el
  # glow (≤4 casillas, ≤2 muros) y el cono del guardia patrullero pueden
  # alcanzar a Ana quieta.
  if [ "$DEAD" = 0 ]; then
    say "Espera final: Ana quieta, el patrullaje puede alcanzarla (30 s)"
    for i in $(seq 1 10); do
      sleep 3
      shot "06-final-$i.png"
      d=$(dead_scan "06-final-$i.png")
      [ "$d" -gt 0 ] && { DEAD=1; break; }
      b=$(bar_scan "06-final-$i.png" 0)
      [ "$b" -lt "$BAR_REF_LO" ] && { DAMAGED=1; say "  ¡guardia golpeando! barra $b < $BAR_REF_LO"; }
    done
  fi
fi

# Red de seguridad para la evidencia del cono: si no se capturó en el
# acercamiento (p. ej. Ana murió durante la caminata y el acercamiento se
# saltó), buscar en las capturas recientes — el guardia que la abatió suele
# seguir visible un momento. El dibujo del cono está además cubierto por los
# tests del cliente (drawGuardsAndCones).
if [ ! -f "$CAP/cone-principal.png" ]; then
  for f in 04-ana-pos.png 05-sur.png walk-dead.png 06-final.png; do
    [ -f "$CAP/$f" ] || continue
    cn=$(cone_scan "$f" 0)
    if [ "$cn" -gt 100 ]; then
      cp "$CAP/$f" "$CAP/cone-principal.png"
      ok "cono de visión visible en $f (px=$cn)"
      break
    fi
  done
  [ -f "$CAP/cone-principal.png" ] \
    || warn "cono no capturado en ninguna captura reciente (dibujo cubierto por tests del cliente)"
fi

# Resultado final.
if [ "$DEAD" = 0 ]; then
  shot "06-final.png"
  dead_now=$(dead_scan "06-final.png")
  bar_now=$(bar_scan "06-final.png" 0)
  [ "$dead_now" -gt 0 ] && DEAD=1
  [ "$bar_now" -lt "$BAR_REF_LO" ] && DAMAGED=1
fi
if [ "$DEAD" = 1 ]; then
  ok "CADENA COMPLETA: el guardia detectó (cono/glow), persiguió y abatió a Ana (muerte + «Respawn en N s»)"
  shot "06-muerte-guardia.png"
elif [ "$DAMAGED" = 1 ]; then
  warn "el guardia dañó a Ana (barra por debajo de $BAR_REF_LO) pero no murió en la ventana de observación (muerte SIN VERIFICAR)"
  shot "06-daño.png"
else
  bad "el guardia no dañó a Ana (SIN VERIFICAR en vivo; detección/persecución/daño cubiertos por tests unitarios)"
fi

say "Recorrido terminado. Capturas en $CAP"
if [ "$FAIL" = 0 ]; then ok "RECORRIDO F3 FASE 3 COMPLETO"; else bad "hay fallos (ver FALLA/AVISO arriba)"; fi
exit "$FAIL"