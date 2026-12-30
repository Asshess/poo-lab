#!/usr/bin/env bash
# Recorrido vivo del DoD de F3 fase 2 (PROMPT-F3 §Fase 2):
# «morir → derrame → otro recoge → respawn a los 5 s con 2 s de
# invulnerabilidad; depositar sube el contador».
#
# Escenario (Xvfb :95; ventanas 768x448 en x=0/768/1536, y=36):
#   Ana   (P1, TANK,     spawn col 15 fila 2) — anfitriona (EmbeddedServer)
#   Luis  (P2, SABOTEUR, spawn col 2 fila 9)  — recoge el derrame y deposita
#   Sofi  (P3, SHOOTER,  spawn col 28 fila 9) — mata a Ana a tiros
#
# Cadena: Ana recoge >=2 cristales en el Núcleo → Sofi se coloca en la casilla
# de la fila 9 que el plan elige (con línea de visión al Núcleo) y abate a Ana
# con 16 disparos (14×10 = 140 = HP del Tanque; la cadencia de 3/s los admite
# a intervalos de ~0.36 s) → el inventario se derrama en el sitio (Núcleo).
# La muerte se confirma por el rojo GUARD de la línea «Respawn en N s» (el HUD
# solo la pinta con el héroe muerto; el OCR de la palabra es poco confiable).
# → Sofi camina a la casilla contigua al spawn de Ana (INVULN del plan); Ana
# renace a los 5 s con HP completo (barra llena) → se escanea el derrame en el
# Núcleo (el cadáver ya se fue) → Sofi la abate OTRA VEZ junto al spawn (muerte
# B, ya sin invulnerabilidad) → renace (respawn B) e invulnerable 2 s: una
# ráfaga de 2 disparos no la dañan y, fuera de la ventana, 3 disparos de
# control sí (30 de daño) → Luis camina al Núcleo, recoge el derrame y deposita
# en su zona (col 0, filas 8-10).
#
# Geometría de cámaras (CameraController.follow = clamp(hero - view/2)):
#   Luis quieto en su spawn (2,9)  -> cam (0,80):   el Núcleo cae en (496,224)
#   Sofi/Ana en col 15             -> cam (112,160): el Núcleo cae en (384,304)
# El centroide naranja de Ana se mide en la ventana de Luis y el violeta de
# Luis en la ventana de Sofi (cámaras fijas; el nombre del HUD de cada ventana
# es del color de SU clase, así que no interfiere con el escaneo).
#
# HUD (OnlineView.hud; bandas medidas empíricamente, coords de ventana):
#   barra de vida y[20,28] x[8,168] (160x8 px de FLOOR_A si hp>maxHp/3);
#   «Cristales: N» y[43,52]; «Depositados: N» y[57,66]; «Respawn en N s»
#   y[71,80] (14 px entre líneas). El nombre de la clase queda en y[14,24].
#
# Uso: bash docs/runbooks/demo-f3-fase-2/run-fase2.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
F2="$HERE/../demo-f2-fase-5"
WORK="${FASE2_WORK:-$HOME/.local/share/crystalheist/f3-fase-2}"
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

TANK_HEX=ff9a3d
SAB_HEX=b07cff
SHOOT_HEX=46e0ff
SPD_ANA=3.4    # TANK baseSpeed (celdas/s)
SPD_LUIS=4.0   # SABOTEUR
SPD_SOFI=4.5   # SHOOTER
# Barra de vida del HUD (OnlineView.hud): fondo BLACK + relleno FLOOR_A
# (#223047) si hp > maxHp/3; región de ventana x[8,168] y[20,28] (160x8 px).
BAR_FULL=1240   # lleno medido 1285 px; un impacto (~10 daño) baja a ~1197
BAR_DMG_LO=850  # 110/140 de HP ~ 1006 px
BAR_DMG_HI=1150

say() { echo "==> $*"; }
ok()  { echo "OK   $*"; }
bad() { echo "FALLA $*"; FAIL=1; }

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

# Conteo de píxeles FLOOR_A (relleno de la barra de vida) en la región de la
# barra de la ventana <wx>: evidencia viva de HP (0 muerto, lleno renacido).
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

# Muerte de Ana: el HUD solo pinta «Respawn en N s» (color GUARD #ff4d5e)
# cuando el héroe está muerto (OnlineView.hud: state()==DEAD && respawnTicks>0).
# Contar el rojo GUARD de esa región es una señal binaria limpia (vivo=0,
# muerto=>200); el OCR de la palabra es poco confiable («Respawmen»,
# «Hzespawn»…). Región: ventana de Ana (wx=0), local y[55,95] x[4,240].
dead_scan() { # dead_scan <png>
  python3 - "$CAP/$1" <<'PY'
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert('RGB')
px = im.load()
n = 0
for y in range(36 + 55, 36 + 95):
    for x in range(4, 240):
        r, g, b = px[x, y]
        if abs(r - 255) <= 50 and abs(g - 77) <= 50 and abs(b - 94) <= 50:
            n += 1
print(n)
PY
}

# Bordes oscuros de los cristales derramados en el Núcleo (la casilla del
# Núcleo se pinta CRYSTAL, así que el cian no sirve; los cristales llevan
# borde BLACK de 2 px). Región de ventana centrada en el Núcleo.
spill_scan() { # spill_scan <png> <wx> <núcleo_x> <núcleo_y>
  scan borders "$CAP/$1" "$2" 36 $(($3 - 44)) $(($4 - 44)) $(($3 + 44)) $(($4 + 44))
}

# center <wid> <wx> <hex> <speed> <tx> <ty> <tag> [x0 y0 x1 y1]
# Lazo cerrado: mueve <wid> hasta que el centroide de <hex> en la ventana
# <wx> quede a <= 6 px de (tx,ty) (coords de ventana; tx,ty ya calculados con
# la cámara fija de esa ventana: x = (col*2+1)*16 - camX,
# y = (row*2+1)*16 + camY - 160). El pulso vale |Δ|/(speed*32) con mínimo
# 0.06 s (un tick del servidor son 33 ms; por debajo el héroe no se mueve y
# el lazo reintentaría para siempre).
# [x0 y0 x1 y1] = sub-región de ventana a escanear (default: ventana entera).
# Sirve para centrar a Sofi (cian) esquivando el Núcleo y sus cristales, que
# también son cian: se acota el escaneo a la franja libre de Núcleo.
center() {
  local wid="$1" wx="$2" hex="$3" speed="$4" tx="$5" ty="$6" tag="$7"
  local rx0="${8:-0}" ry0="${9:-0}" rx1="${10:-768}" ry1="${11:-448}"
  local i cx cy dx dy key t ax ay pps
  pps=$(awk -v s="$speed" 'BEGIN{printf "%.1f", s*32}')
  for i in 1 2 3 4 5 6 7 8; do
    shot "center-$tag-$i.png"
    read -r cnt cx cy <<< "$(scan centroid "$CAP/center-$tag-$i.png" "$wx" 36 "$hex" 30 "$rx0" "$ry0" "$rx1" "$ry1")"
    if [ "${cnt:-0}" -le 0 ]; then
      bad "centrado $tag: sin centroide de $hex en la ventana $wx"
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
  bad "centrado $tag: no quedó a <=6px de ($tx,$ty) (Δ=${dx},${dy})"
  return 1
}

# walk <wid> <segs> <speed> <modo> [inicio] — recorre tramos rectos con un
# sostén por tramo (t = celdas/speed) y sleep 0.25 entre tramos. Con
# centrado por casilla al final de cada tramo:
#   modo "ana": centroide naranja en la ventana de Luis (wx=768); se salta
#     el centrado en filas <= 2 (Ana queda a media ventana, centroide sesado).
#   modo "lui": centroide violeta en la ventana de Sofi (wx=1536).
#   modo "sofi": centroide cian en la ventana de Luis (wx=768), región y<200
#     para esquivar el Núcleo (también cian); arranca en [inicio] (SOFI_TARGET).
#   modo "open": sin centrado (Sofi: su fila 9 la verifica el plan).
# [inicio] = celda "col:row" de partida cuando el héroe NO arranca en su
#   spawn (p. ej. Luis en el Test 6 parte del Núcleo (15,9), no de (2,9)).
#   Sin él, la posición inicial se deriva del spawn fijo de cada héroe.
walk() {
  local wid="$1" segs="$2" speed="$3" modo="$4" inicio="${5:-}"
  local seg dir n t col row i=0
  col=-1; row=-1
  for seg in $segs; do
    dir=${seg%%:*}; n=${seg##*:}
    t=$(awk -v n="$n" -v s="$speed" 'BEGIN{printf "%.2f", n/s}')
    hold "$wid" "$(keyof "$dir")" "$t"
    sleep 0.25
    case "$modo" in
      open) continue ;;
    esac
    if [ "$col" -lt 0 ]; then
      # primer tramo: posición inicial (explícita o el spawn fijo)
      if [ -n "$inicio" ]; then
        col="${inicio%%:*}"; row="${inicio##*:}"
      else
        case "$wid" in
          "$A") col=15; row=2 ;;   # Ana
          "$L") col=2;  row=9 ;;   # Luis
        esac
      fi
    fi
    case "$dir" in
      up) row=$((row-n)) ;; down) row=$((row+n)) ;;
      left) col=$((col-n)) ;; right) col=$((col+n)) ;;
    esac
    case "$modo" in
      ana)
        # casillas de la fila <= 2: a ese alto el héroe queda a media ventana
        # de Luis (centroide sesgado) — se avanza open-loop hasta salir de ahí
        [ "$row" -le 2 ] && continue
        # imagen (coords de ventana): x = (col*2+1)*16 - camX,
        # y = (row*2+1)*16 + camY - 160; cámara de Luis = (0,80).
        center "$A" 768 "$TANK_HEX" "$speed" \
            $(( (col*2+1)*16 )) $(( (row*2+1)*16-80 )) "ana$i"
        ;;
      lui)
        # cámara de Sofi en (15,3) = (112,160): las columnas <= 3 quedan a la
        # izquierda de la ventana (sin centroide violeta) — open-loop hasta ahí.
        [ "$col" -le 3 ] && continue
        center "$L" 1536 "$SAB_HEX" "$speed" \
            $(( (col*2+1)*16-112 )) $(( (row*2+1)*16 )) "lui$i"
        ;;
      sofi)
        # Sofi (cian) en la ventana de LUIS (wx=768, cámara (0,80) fija: Luis
        # sigue en su spawn (2,9) y con carried=0, así que su HUD no pinta texto
        # cian). Mapeo de esa ventana: x=col*32+16, y=row*32-64. La región
        # y<200 esquiva el Núcleo (496,224) y sus cristales (y≈224, también
        # cian): lo único cian ahí es Sofi. El lazo por tramo corrige el error
        # acumulado del open-loop (corrida 10: Sofi se quedó a medias del camino
        # en (19,5) y no alcanzó a Ana en la muerte B). Cada tramo BFS es una
        # recta sin obstáculos, así que el centrado nunca choca con muros.
        # Fila <=2: Sofi queda en el borde alto de la ventana (y=0, medio sprite
        # fuera, centroide sesado) — open-loop hasta que baja (como "ana").
        [ "$row" -le 2 ] && continue
        center "$S" 768 "$SHOOT_HEX" "$speed" \
            $(( (col*2+1)*16 )) $(( (row*2+1)*16-80 )) "sofi$i" 0 0 768 200
        ;;
    esac || return 1
    i=$((i+1))
  done
  return 0
}

# ======================================================================
# Lobby -> partida -> mapa -> plan de movimiento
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
# Sofi (SHOOTER, spawn P3 col 28 fila 9): la sala tiene SLOTS=3 y exige las
# 3 plazas para arrancar (allReady); su spawn queda fuera de las vistas.
S=$(launch_client "client-Sofi.log" --mode online --host 127.0.0.1 --port 5555 --name Sofi) || exit 1
place "$S" 1536
# GenMap se compila EN EL LOBBY: tras el arranque solo queda ejecutarlo.
"$JAVAC" -cp "$PROJ/core/target/classes" -d "$WORK" "$F2/GenMap.java" >/dev/null 2>&1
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
# T0 = instante del log de startMatch (fin del countdown): ancla de los
# tiempos de cristal (primero en T0+6, uno cada 6 s, tope 8 sueltos).
T0=$(date +%s.%N)
seed=$(echo "$line" | sed -nE 's/.*semilla ([0-9]+).*/\1/p')
style=$(echo "$line" | sed -nE 's/.*estilo ([A-ZÚ]+).*/\1/p')
[ -n "$seed" ] && [ -n "$style" ] \
    && ok "partida: semilla $seed estilo $style" \
    || { bad "partida: sin semilla/estilo en el log"; exit 1; }

# Cuadrícula real + plan BFS del recorrido (rutas por semilla).
"$J" -cp "$PROJ/core/target/classes:$WORK" GenMap "$seed" "$style" > "$WORK/grid.txt"
plan=$(python3 "$HERE/plan_fase2.py" "$WORK/grid.txt") || { bad "plan: $plan"; exit 1; }
echo "$plan"
sofi_c=$(echo "$plan" | awk '/^SOFI_TARGET/{print $2}')
sofi_r=$(echo "$plan" | awk '/^SOFI_TARGET/{print $3}')
invuln_line=$(echo "$plan" | grep '^INVULN')
HAS_INVULN=1
if [ "$invuln_line" = "INVULN_NONE" ]; then
  HAS_INVULN=0
else
  inv_c=$(echo "$invuln_line" | awk '{print $2}')
  inv_r=$(echo "$invuln_line" | awk '{print $3}')
  inv_face=$(echo "$invuln_line" | awk '{print $4}')
fi
path_ana=$(echo "$plan" | sed -n 's/^PATH_ANA //p')
path_sofi=$(echo "$plan" | sed -n 's/^PATH_SOFI //p')
path_sofi2=$(echo "$plan" | sed -n 's/^PATH_SOFI2 //p')
path_luis=$(echo "$plan" | sed -n 's/^PATH_LUIS //p')
path_depot=$(echo "$plan" | sed -n 's/^PATH_DEPOT //p')
depot_c=$(echo "$plan" | awk '/^DEPOT_CELL/{print $2}')
depot_r=$(echo "$plan" | awk '/^DEPOT_CELL/{print $3}')
say "Plan: Sofi dispara desde ($sofi_c,$sofi_r); INVULN=$( [ "$HAS_INVULN" = 1 ] && echo "($inv_c,$inv_r mirando $inv_face)" || echo "NINGUNA" )"

# ===== Test 1: Ana recoge >= 2 cristales en el Núcleo ===================
say "Ana camina del spawn al Núcleo (BFS con centrado por casilla)"
walk "$A" "$path_ana" "$SPD_ANA" ana || exit 1

# Recogida automática (AABB): el HUD de Ana marca «Cristales: N». El OCR
# muerde a veces la palabra pero acierta el dígito; la única cifra de la
# región (y[29,44], bajo la barra y[20,28]) es el contador.
say "Esperando «Cristales: N>=2» en el HUD de Ana"
carried=0
for _ in $(seq 1 25); do
  shot "01-poll.png"
  n=$(ocr "01-poll.png" 0 4 40 220 56 | grep -oE '[0-9]+' | head -1)
  if [ -n "$n" ] && [ "$n" -ge 2 ]; then carried=$n; break; fi
  [ -n "$n" ] && say "  (HUD marca $n; esperando más cristales)"
  sleep 0.7
done
shot "01-ana-cristales.png"
[ "$carried" -ge 2 ] && ok "recogida: «Cristales: $carried» en el HUD de Ana" \
    || { bad "recogida: el HUD nunca marcó >= 2 cristales"; exit 1; }

# ===== Test 2: Sofi abate a Ana a tiros (RF-14: muerte por daño) ========
say "Sofi camina a la casilla de disparo ($sofi_c,$sofi_r) con LOS al Núcleo"
walk "$S" "$path_sofi" "$SPD_SOFI" open || exit 1
# facing = última dirección de movimiento. El plan termina al oeste en las 20
# semillas probadas, pero la semilla en vivo es cualquiera: un toque de 0.06 s
# hacia el oeste fija facing=oeste (el cliente lo setea con mask!=0 aunque el
# servidor no mueva al héroe por debajo de un tick).
hold "$S" a 0.06
sleep 0.4
say "Sofi dispara: rondas de 16 pulsaciones (~0.36 s entre pulsos; la cadencia de 3/s las admite todas)"
dead=0; bar=0; red=0
for round in 1 2 3; do
  for i in $(seq 1 16); do press "$S" j; done
  sleep 0.8
  shot "02-kill-r$round.png"
  bar=$(bar_scan "02-kill-r$round.png" 0)
  red=$(dead_scan "02-kill-r$round.png")
  say "  ronda $round: barra de Ana=${bar}px, rojo respawn=${red}px"
  # La muerte se confirma por el rojo GUARD de la línea «Respawn en N s», que
  # el HUD solo pinta con el héroe muerto (señal binaria: vivo=0, muerto>200).
  # La barra muerta (~36-161 px) se solapa con un vivo con poco HP, y el OCR de
  # la palabra es poco confiable («Respawmen», «Hzespawn»…); el color no miente.
  if [ "$red" -gt 50 ]; then
    dead=1; Td=$(date +%s.%N); break
  fi
done
shot "02-ana-muerta.png"
[ "$dead" = 1 ] && ok "muerte: Ana abatida (rojo respawn ${red}px)" \
    || { bad "muerte: Ana sobrevivió a 48 disparos"; exit 1; }

# El derrame (RF-14) se comprueba en el Test 4, DESPUÉS del respawn: el
# cadáver de Ana se dibuja encima del sitio de la muerte hasta que renace, y
# su color translúcido mezcla los bordes BLACK de los cristales derramados
# (un escaneo de píxeles <20 no los ve). Tras el respawn el cadáver ya se
# fue y los cristales quedan visibles. Ojo: el Núcleo también genera cristales
# en su casilla, así que este escaneo confirma el pipeline
# derrame→snapshot→render; la atribución exacta del derrame (suelto en el
# sitio de la muerte, recogida por cualquiera) la da el test unitario
# `WorldLifeTest.alMorirElInventarioSeDerramaEnElSitio`.

# ===== Test 4: respawn a los 5 s + invulnerabilidad de 2 s (RF-17) ======
# Sofi camina a la casilla contigua al spawn de Ana (INVULN del plan) y
# espera ahí: la barra de HP de Ana se sincroniza con el snapshot, así que
# «barra llena» = renacida con HP completo. La ventana de invulnerabilidad
# es [Td+5, Td+7]; el veredicto final se emite tras el control de geometría
# (Test 7), que prueba que los disparos de Sofi alcanzan a Ana.
if [ "$HAS_INVULN" = 1 ]; then
  say "Sofi camina a ($inv_c,$inv_r) junto al spawn de Ana (closed-loop por tramo)"
  walk "$S" "$path_sofi2" "$SPD_SOFI" sofi "$sofi_c:$sofi_r" || exit 1
  # toque hacia la dirección del plan: fija el facing sin salir de la casilla
  hold "$S" "$(keyof "$inv_face")" 0.06
  sleep 0.4

  # Poll del respawn A (barra llena = HP completo): Ana renace en su spawn.
  # Esto ocurre mientras Sofi caminaba (~5.5 s), así que al llegar Ana ya puede
  # estar renacida; el poll lo confirma sin suposiciones de timing.
  say "Esperando el respawn de Ana (barra llena = HP completo)"
  respawned=0
  for i in $(seq 1 30); do
    shot "04-resp1.png"
    bar_r=$(bar_scan "04-resp1.png" 0)
    if [ "$bar_r" -ge "$BAR_FULL" ]; then respawned=1; break; fi
    sleep 0.25
  done
  [ "$respawned" = 1 ] && ok "respawn: Ana renació con HP completo (barra ${bar_r}px)" \
      || bad "respawn: la barra de Ana nunca se llenó tras la muerte"
  shot "04-ana-renacida.png"

  # Margen de 2.5 s para que caduque la invulnerabilidad de spawn (#1). Así la
  # muerte B siguiente la aplica Ana YA vulnerable, sin depender de cuánto
  # tardó el camino de Sofi: si llegara poco después del respawn, la ventana
  # [respawn, respawn+2] seguiría abierta y los disparos de la muerte B se
  # ignorarían (falso «sobrevivió»).
  sleep 2.5

  # Muerte B: Sofi (adyacente al spawn, mirando hacia él) abate a Ana otra vez.
  # 16 pulsaciones x 10 de daño = 160 > 140 (HP del Tanque): la matan con
  # holgura. Se confirma por el OCR del contador de respawn (patrón «resp»,
  # tolerante a errores del OCR). Td ancla la ventana de la invulnerabilidad #2.
  say "Sofi abate a Ana junto a su spawn (16 pulsaciones, muerte B)"
  deadB=0
  for i in $(seq 1 16); do press "$S" j; done
  sleep 0.8
  shot "04-killB.png"
  redB=$(dead_scan "04-killB.png")
  if [ "$redB" -gt 50 ]; then deadB=1; Td=$(date +%s.%N); fi
  [ "$deadB" = 1 ] \
      && ok "muerte B: Ana abatida junto al spawn (rojo respawn ${redB}px)" \
      || { bad "muerte B: Ana sobrevivió a 16 disparos contiguos"; exit 1; }

  # Poll del respawn B con escaneo rápido (0.2 s): en cuanto la barra se llene,
  # la ráfaga cae dentro de [respawn B, respawn B+2 s].
  say "Esperando el respawn B (escaneo rápido para no perder la ventana)"
  respawnedB=0
  for i in $(seq 1 30); do
    shot "04-respB.png"
    bar_rB=$(bar_scan "04-respB.png" 0)
    if [ "$bar_rB" -ge "$BAR_FULL" ]; then respawnedB=1; break; fi
    sleep 0.2
  done
  [ "$respawnedB" = 1 ] \
      && ok "respawn B: barra llena (${bar_rB}px) — ventana de invulnerabilidad abierta" \
      || bad "respawn B: la barra nunca se llenó"

  # Invulnerabilidad (RF-17): ráfaga de 2 disparos JUSTO después del respawn B,
  # cuando Ana está invulnerable. El intervalo 0.36 s es >= la cadencia de la
  # clase (3/s -> cooldown 0.333 s), así que ambas pulsaciones se procesan.
  # Una sola lectura al final: si la invulnerabilidad funciona, la barra sigue
  # llena (los 2 impactos se ignoran). El control del Test 7 prueba que los
  # disparos alcanzan a Ana (geometría); sin ese control, «barra llena» no
  # probaría nada (podían no alcanzarla).
  press "$S" j; sleep 0.36
  press "$S" j; sleep 0.30
  shot "04-inv.png"
  bar_inv=$(bar_scan "04-inv.png" 0)
  el_inv=$(awk -v td="$Td" -v n="$(date +%s.%N)" 'BEGIN{printf "%.1f", n-td}')
  say "invulnerabilidad: tras la ráfaga, barra=${bar_inv}px (t=+${el_inv}s; lleno=${BAR_FULL})"

  # Derrame (RF-14, moved here): el cadáver de Ana ya se fue (renació), así
  # que los cristales derramados en el sitio de la muerte (el Núcleo) quedan
  # visibles. La casilla del Núcleo se pinta CRYSTAL, así que se cuentan los
  # BORDES OSCUROS (BLACK de 2 px), no el cian. Cámara fija de Luis: el Núcleo
  # cae en (496,224).
  shot "03-spill.png"
  spill_scan "03-spill.png" 768 496 224 > "$WORK/spill1.txt"
  b1=$(cat "$WORK/spill1.txt")
  say "Bordes oscuros de cristales en el Núcleo (vista de Luis): ${b1}px"
  [ "$b1" -gt 30 ] \
      && ok "derrame: cristales con borde oscuro en el sitio de la muerte (pipeline derrame→snapshot→render)" \
      || bad "derrame: sin cristales en el Núcleo tras la muerte (bordes ${b1}px)"
else
  say "INVULN_NONE: sin casilla contigua al spawn — respawn/invulnerabilidad/derrame quedan SIN VERIFICAR en vivo"
  bar_inv=0; el_inv=99; b1=0
fi

# ===== Test 5: Luis recoge el derrame del Núcleo =========================
# Camina con centrado por casilla en la ventana de Sofi (cámara fija (112,160)
# mientras Sofi espera en (15,3)). Al llegar, el derrame (a <=6 px del centro
# de la casilla) puede quedar a hasta 12 px del centro de Luis —la recogida
# exige <=9.6 px por eje—, así que tras el OCR se barre con empujones de
# 0.08 s (~10 px) hasta que el HUD marque cristales.
say "Luis camina del spawn al Núcleo (BFS con centrado por casilla)"
walk "$L" "$path_luis" "$SPD_LUIS" lui || exit 1
say "Esperando «Cristales: N>=1» en el HUD de Luis (el derrame está en su casilla)"
luis_carry=0
for i in $(seq 1 8); do
  shot "05-poll.png"
  n=$(ocr "05-poll.png" 768 4 40 220 56 | grep -oE '[0-9]+' | head -1)
  if [ -n "$n" ] && [ "$n" -ge 1 ]; then luis_carry=$n; break; fi
  sleep 0.6
done
if [ "$luis_carry" -lt 1 ]; then
  say "Barriendo la casilla del Núcleo con empujones (el derrame puede quedar a <=12 px)"
  for key in a w s d a w s d; do
    hold "$L" "$key" 0.08
    sleep 0.35
    shot "05-sweep.png"
    n=$(ocr "05-sweep.png" 768 4 40 220 56 | grep -oE '[0-9]+' | head -1)
    if [ -n "$n" ] && [ "$n" -ge 1 ]; then luis_carry=$n; break; fi
  done
fi
shot "05-luis-cristales.png"
[ "$luis_carry" -ge 1 ] && ok "recogida del derrame: «Cristales: $luis_carry» en el HUD de Luis" \
    || bad "recogida: Luis no recogió ni un cristal del derrame"

# ===== Test 6: depósito en la zona de escape (RF-11) =====================
# Walk closed-loop (modo "lui": centrado por casilla con el centroide violeta
# en la ventana de Sofi) PARTIENDO DEL NÚCLEO (15,9) —no del spawn (2,9)—. El
# open-loop se descartó: en el laberinto deriva, roza muros y Luis se quedaba
# a ~12 casillas de la zona (corrida 7). El centrado lo deja en (6,9) tras el
# tramo "up:3"; el último tramo "left:6" (cols <=3, fuera de la ventana de
# Sofi) es open-loop a propósito, pero la fila 9 cols 0-6 es un pasillo
# recto y los empujones al oeste convergen (la col 0 es el borde).
# El peso de los cristales reduce la velocidad (GameConfig.effectiveSpeed =
# base/(1+0.15*crystals)). Con los luis_carry cristales recogidos, los sostenes
# y pulsos de este walk deben ir a la velocidad EFECTIVA; con la base (4.0) se
# quedan cortos — corrida 11: el sostén left:5 a 4.0 celdas/s solo avanzó ~2.4
# celdas y el centrado arrancó 82 px del objetivo sin converger en 6 iteraciones.
spd_luis_depot=$(awk -v s="$SPD_LUIS" -v n="$luis_carry" 'BEGIN{printf "%.2f", s/(1+0.15*n)}')
say "Luis camina a su zona de escape ($depot_c,$depot_r) [closed-loop, ${spd_luis_depot} celdas/s con $luis_carry cristales]"
walk "$L" "$path_depot" "$spd_luis_depot" lui 15:9 || exit 1
# El depósito exige la casilla del CENTRO del héroe dentro de su zona; si el
# tramo final se queda una casilla al este, un empujón al oeste converge.
depo=0
for nudge in 1 2 3 4 5 6 7 8; do
  shot "06-depo.png"
  n=$(ocr "06-depo.png" 768 4 54 220 70 | grep -oE '[0-9]+' | head -1)
  if [ -n "$n" ] && [ "$n" -ge 1 ]; then depo=$n; break; fi
  hold "$L" a 0.20
  sleep 0.4
done
shot "06-luis-deposita.png"
[ "$depo" -ge 1 ] && ok "depósito: «Depositados: $depo» en el HUD de Luis" \
    || bad "depósito: el HUD nunca marcó «Depositados» >= 1"

# ===== Test 7: control de geometría + veredicto de invulnerabilidad ======
# Tres disparos de Sofi FUERA de la ventana de invulnerabilidad deben bajar
# la barra ~274 px (30 de daño: 30/140 del ancho de 1280 px). Si el control
# falla, los disparos de invulnerabilidad no prueban nada (podían no alcanzar
# a Ana) y el veredicto se anula.
say "Disparos de control: 3 pulsaciones fuera de la ventana de invulnerabilidad"
shot "07-pre.png"
bar_before=$(bar_scan "07-pre.png" 0)
for i in $(seq 1 3); do press "$S" j; done
sleep 0.8
shot "07-post.png"
bar_after=$(bar_scan "07-post.png" 0)
drop=$((bar_before - bar_after))
say "barra: ${bar_before}px -> ${bar_after}px (caída ${drop}px; esperado ~274)"
geometry_ok=0
if [ "$drop" -ge 174 ] && [ "$drop" -le 374 ]; then
  geometry_ok=1
  ok "control: 3 disparos bajaron la barra ${drop}px (~30 de daño)"
else
  bad "control: los 3 disparos no bajaron la barra (${bar_before} -> ${bar_after})"
fi

if [ "$HAS_INVULN" = 1 ]; then
  if [ "$geometry_ok" != 1 ]; then
    bad "invulnerabilidad: SIN VERIFICAR (el control de geometría falló)"
  elif [ "$bar_inv" -ge "$BAR_FULL" ]; then
    ok "invulnerabilidad: la ráfaga de 2 disparos fue ignorada con la barra llena (geometría confirmada)"
  elif awk -v e="$el_inv" 'BEGIN{exit !(e<=7.5)}'; then
    bad "invulnerabilidad: la ráfaga dañó a Ana dentro de la ventana (barra ${bar_inv}px, t=+${el_inv}s)"
  else
    say "SIN VERIFICAR: la ráfaga de invulnerabilidad cayó fuera de la ventana (t=+${el_inv}s)"
  fi
fi

shot "08-final.png"
say "Resumen: FAIL=$FAIL (capturas en $CAP)"
exit "$FAIL"
