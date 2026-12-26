#!/usr/bin/env bash
# Recorrido vivo del DoD de F3 fase 1 (PROMPT-F3 §Fase 1):
# «cristales aparecen en el Núcleo, un héroe los recoge, la velocidad baja
# visiblemente y el glow se ve en las otras ventanas».
#
# Escenario (Xvfb :95; ventanas 768x448 en x=0/768/1536, y=36):
#   Ana   (P1, spawn col 15 fila 2, TANK naranja)    — anfitriona (EmbeddedServer)
#   Luis  (P2, spawn col 2 fila 9, SABOTEUR morado)  — observador estático
#   Sofi  (P3, spawn col 28 fila 9, SHOOTER cian)    — relleno: SLOTS=3 exige
#   las 3 plazas para arrancar (allReady); su spawn queda fuera de ambas vistas.
#   Núcleo (col 15, fila 9) y spawns fijos (MapTemplate); el mapa se
#   regenera con GenMap desde la semilla/estilo que loguea el servidor.
#
# Velocidad: la cámara de Luis queda fija (no se mueve, cámara clampada),
# así que el centroide naranja de Ana en SU ventana mide el desplazamiento
# real. La medición BASE (sin botín, con garantía: los cristales solo nacen
# en el Núcleo y Ana aún no llega) se toma en ruta, durante el tramo BASE;
# la medición con botín reutiliza el MISMO sostén en el tramo MEASURE del
# Núcleo. Ratio esperado: n=2 -> 0.769; n=3 -> 0.690; n=4 -> 0.625.
#
# Uso: bash docs/runbooks/demo-f3-fase-1/run-fase1.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
F2="$HERE/../demo-f2-fase-5"
WORK="${FASE1_WORK:-$HOME/.local/share/crystalheist/f3-fase-1}"
CAP="$HERE/capturas"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
XD="$F2/xd.py"
OCRP="$F2/ocr_region.py"
SCAN="$HERE/scan_fase1.py"
export DISPLAY=:95
mkdir -p "$WORK" "$CAP"
FAIL=0
trap stop_all EXIT

# TANK: 3.4 celdas/s = 108.8 px/s (sin botín). Núcleo en pantalla:
# Ana (cámara la sigue en el spawn) -> (384,304); Luis (clampada) -> (496,224).
SPEED_PX=108.8
TANK_HEX=ff9a3d
ANACORE_X=384 ANACORE_Y=304
LUICORE_X=496 LUICORE_Y=224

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
hold()  { # hold <wid> <tecla> <segundos> — preciso: UN solo proceso xd
  # (down/sleep/up en 3 procesos extendía cada sostén ~0.25 s por el
  # arranque de Python del proceso `up`: un pulso de 0.04 s movía ~1
  # casilla entera. `xd key` hace foco+press+sleep+release atómico.)
  local ms=$(awk -v s="$3" 'BEGIN{printf "%d", s*1000}')
  python3 "$XD" key "$1" "$2" "$ms" 1 >/dev/null
}
shot() { import -window root "$CAP/$1"; }
ocr() { # ocr <png> <wx> <x0> <y0> <x1> <y1>
  python3 "$OCRP" "$CAP/$1" "$2" 36 "$3" "$4" "$5" "$6" 2>/dev/null
}
scan() { # scan <cmd> <png> ... -> la captura vive en $CAP
  local cmd="$1" png="$2"; shift 2
  case "$png" in /*) ;; *) png="$CAP/$png" ;; esac
  python3 "$SCAN" "$cmd" "$png" "$@"
}
# Centroide naranja de Ana en la ventana de Luis (coords de ventana).
ana_centroid() {
  scan centroid "$CAP/$1" 768 36 "$TANK_HEX" 30 0 0 768 448
}
abs() { awk -v a="$1" -v b="$2" 'BEGIN{d=a-b; if(d<0)d=-d; printf "%.1f", d}'; }

# ======================================================================
# Lobby -> partida -> mapa -> plan de movimiento
# ======================================================================
say "Lobby: Ana aloja (EmbeddedServer) y Luis entra por 127.0.0.1"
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
# Sofi (SHOOTER cian, spawn P3 col 28 fila 9): la sala tiene SLOTS=3 y
# allReady() exige las 3 plazas; ella no interfiere (su spawn queda fuera
# de la vista de Ana y de Luis, y no hay guardias hasta la fase 3).
S=$(launch_client "client-Sofi.log" --mode online --host 127.0.0.1 --port 5555 --name Sofi) || exit 1
place "$S" 1536
# GenMap se compila EN EL LOBBY: tras el arranque de la partida solo queda
# ejecutarlo (~0.4 s) para que Ana camine antes del cristal de T0+6.
"$JAVAC" -cp "$PROJ/core/target/classes" -d "$WORK" "$F2/GenMap.java" >/dev/null 2>&1
sleep 1.8

# Clases: Ana TANK (d+j), Luis SABOTEUR (d+d+j), Sofi SHOOTER (j).
# Colores distintos del cian de los cristales para el pixel scan de Ana.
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
# tiempos de cristal (primero en T0+6, tope de 8 sueltos cada 6 s).
T0=$(date +%s.%N)
seed=$(echo "$line" | sed -nE 's/.*semilla ([0-9]+).*/\1/p')
style=$(echo "$line" | sed -nE 's/.*estilo ([A-ZÚ]+).*/\1/p')
[ -n "$seed" ] && [ -n "$style" ] \
    && ok "partida: semilla $seed estilo $style" \
    || { bad "partida: sin semilla/estilo en el log"; exit 1; }

# Cuadrícula real + plan BFS (spawn Ana -> Núcleo; tramo de medición).
"$J" -cp "$PROJ/core/target/classes:$WORK" GenMap "$seed" "$style" > "$WORK/grid.txt"
plan=$(python3 "$HERE/bfs_path.py" "$WORK/grid.txt") || { bad "BFS: $plan"; exit 1; }
echo "$plan"
path_segs=$(echo "$plan" | grep '^PATH' | sed 's/^PATH //')
measure=$(echo "$plan" | grep '^MEASURE' | sed 's/^MEASURE //')
mdir=$(echo "$measure" | cut -d' ' -f1)
mrun=$(echo "$measure" | cut -d' ' -f2)
# Sostén de la medición base = el hold del tramo BASE (n/3.4); la
# medición post-recogida reutiliza el MISMO sostén para comparar.
base=$(echo "$plan" | grep '^BASE' | sed 's/^BASE //')
bidx=$(echo "$base" | cut -d' ' -f1)
bdir=$(echo "$base" | cut -d' ' -f2)
brun=$(echo "$base" | cut -d' ' -f3)
say "Plan: medir base en el tramo #$bidx $bdir:$brun; con botín en $mdir:$mrun"

keyof() { case "$1" in up) echo w ;; down) echo s ;; left) echo a ;; right) echo d ;; esac; }
opposite() { case "$1" in up) echo down ;; down) echo up ;; left) echo right ;; right) echo left ;; esac; }

# Conduce un tramo recto (celdas) a la velocidad TANK sin botín. Con el
# sostén preciso de `xd key` y velocidad constante (sin aceleración), el
# factor 1.0 recorre exactamente n casillas ± el ruido de un tick (3.6
# px); el centrado posterior corrige ese resto.
walk_seg() { # walk_seg <wid> <dir> <celdas> [factor]
  local t; t=$(awk -v n="$3" -v s=3.4 -v f="${4:-1.0}" 'BEGIN{printf "%.2f", n/s*f}')
  hold "$1" "$(keyof "$2")" "$t"
}

# Espera hasta <segundos> después de T0 (ancla: log «partida empezó»).
wait_until() {
  local now target d
  now=$(date +%s.%N)
  target=$(awk -v t0="$T0" -v s="$1" 'BEGIN{printf "%.2f", t0+s}')
  if awk -v t="$target" -v n="$now" 'BEGIN{exit !(t>n)}'; then
    d=$(awk -v t="$target" -v n="$now" 'BEGIN{printf "%.2f", t-n}')
    sleep "$d"
  fi
}

# Centrado en lazo cerrado sobre LOS EJES PEDIDOS (x, y o ambos): deja el
# centroide naranja de Ana a <= 6 px del centro de la casilla (col,row) en
# la vista de Luis. En el camino se usan DOS ejes en la casilla final de
# cada tramo: el ruido de cuantización del tick (3.6 px) y el undershoot
# dejan el cuadrado (19 px) montado en el borde de la esquina (holgura
# 6.5 px) y el siguiente sostén enreda contra la pared diagonal. Con el
# sostén preciso de `xd key` el pulso vale |Δ|/108.8 s (velocidad TANK
# constante, sin aceleración) con un mínimo de 0.06 s (~6.5 px): por
# debajo de un tick (33 ms) el servidor puede no mover al héroe y el
# lazo reintentaría para siempre.
center_cell() { # center_cell <col> <row> <tag> <x|y|both>
  local col="$1" row="$2" tag="$3" axis="$4"
  local i cx cy dx dy key t tx ty ax ay
  tx=$(( (col * 2 + 1) * 16 ))        # (col+0.5)*32, camX de Luis = 0
  ty=$(( (row * 2 + 1) * 16 - 80 ))   # (row+0.5)*32 + camY(80) - 160
  for i in 1 2 3 4 5 6; do
    shot "center-$tag-$i.png"
    read -r _ cx cy <<< "$(ana_centroid "center-$tag-$i.png")"
    dx=$(awk -v a="$cx" -v b="$tx" 'BEGIN{printf "%.1f", a-b}')
    dy=$(awk -v a="$cy" -v b="$ty" 'BEGIN{printf "%.1f", a-b}')
    ax=$(awk -v x="$dx" 'BEGIN{printf "%.1f", x<0?-x:x}')
    ay=$(awk -v y="$dy" 'BEGIN{printf "%.1f", y<0?-y:y}')
    case "$axis" in
      x)    awk -v a="$ax" 'BEGIN{exit !(a<=6)}' && return 0 ;;
      y)    awk -v a="$ay" 'BEGIN{exit !(a<=6)}' && return 0 ;;
      both) awk -v a="$ax" -v b="$ay" 'BEGIN{exit !(a<=6 && b<=6)}' && return 0 ;;
    esac
    if [ "$axis" = y ]; then
      # dy<0 => Ana ARRIBA del objetivo (la imagen crece hacia abajo) => s
      key=w; awk -v y="$dy" 'BEGIN{exit !(y<0)}' && key=s
      t=$(awk -v y="$dy" 'BEGIN{v=y<0?-y:y; v=v/108.8; if(v<0.06)v=0.06; if(v>0.3)v=0.3; printf "%.2f", v}')
    elif [ "$axis" = x ]; then
      key=a; awk -v x="$dx" 'BEGIN{exit !(x<0)}' && key=d
      t=$(awk -v x="$dx" 'BEGIN{v=x<0?-x:x; v=v/108.8; if(v<0.06)v=0.06; if(v>0.3)v=0.3; printf "%.2f", v}')
    else
      key=s
      if awk -v x="$dx" -v y="$dy" 'BEGIN{ax=x<0?-x:x; ay=y<0?-y:y; exit !(ax>ay)}'; then
        key=a; awk -v x="$dx" 'BEGIN{exit !(x<0)}' && key=d
      else
        awk -v y="$dy" 'BEGIN{exit !(y<0)}' && key=s || key=w
      fi
      t=$(awk -v x="$dx" -v y="$dy" 'BEGIN{ax=x<0?-x:x; ay=y<0?-y:y; m=ax>ay?ax:ay; v=m/108.8; if(v<0.06)v=0.06; if(v>0.3)v=0.3; printf "%.2f", v}')
    fi
    hold "$A" "$key" "$t"
    sleep 0.3
  done
  bad "centrado $tag: Ana no quedó en la casilla ($col,$row) eje $axis (Δ=${dx},${dy})"
  return 1
}

# ===== Test A: el primer cristal nace en el Núcleo en T0+6 =============
# Ana todavía espera en su spawn (el camino arranca en T0+7.8): no puede
# recogerlo antes del escaneo, sin carreras de tiempos.
wait_until 6.8
shot "01-core-crystals.png"
b_ana=$(scan borders "01-core-crystals.png" 0 36 $((ANACORE_X-44)) $((ANACORE_Y-44)) $((ANACORE_X+44)) $((ANACORE_Y+44)))
b_lui=$(scan borders "01-core-crystals.png" 768 36 $((LUICORE_X-44)) $((LUICORE_Y-44)) $((LUICORE_X+44)) $((LUICORE_Y+44)))
if [ "$b_ana" -le 30 ] || [ "$b_lui" -le 30 ]; then
  sleep 0.8
  shot "01-core-crystals-retry.png"
  b_ana=$(scan borders "01-core-crystals-retry.png" 0 36 $((ANACORE_X-44)) $((ANACORE_Y-44)) $((ANACORE_X+44)) $((ANACORE_Y+44)))
  b_lui=$(scan borders "01-core-crystals-retry.png" 768 36 $((LUICORE_X-44)) $((LUICORE_Y-44)) $((LUICORE_X+44)) $((LUICORE_Y+44)))
fi
say "Bordes oscuros del cristal en el Núcleo: Ana ${b_ana}px, Luis ${b_lui}px"
if [ "$b_ana" -gt 30 ] && [ "$b_lui" -gt 30 ]; then
  ok "Test A: cristal suelto visible en el Núcleo (ambas ventanas)"
else
  bad "Test A: sin cristal en el Núcleo (bordes ${b_ana}/${b_lui} <= 30)"
fi

# ===== Camino del spawn al Núcleo, con medición BASE en ruta ===========
# El tramo BASE se mide DURANTE su sostén: Ana aún no ha llegado al Núcleo
# y los cristales solo nacen allí, así que la medición base es sin botín
# con garantía (independiente del reloj).
say "Ana camina del spawn al Núcleo (BFS con centrado por casilla)"
wait_until 7.8
col=15; row=2
i=0
t_base=$(awk -v n="$brun" -v s=3.4 'BEGIN{printf "%.2f", n/s}')
for seg in $path_segs; do
  dir=${seg%%:*}; n=${seg##*:}
  if [ "$i" = "$bidx" ]; then
    say "Medición base (sin botín): sostén ${t_base}s hacia $dir"
    shot "02-base-a.png"
    read -r _ c1x c1y <<< "$(ana_centroid "02-base-a.png")"
    hold "$A" "$(keyof "$dir")" "$t_base"
    sleep 0.6
    shot "02-base-b.png"
    read -r _ c2x c2y <<< "$(ana_centroid "02-base-b.png")"
    if [ "$dir" = left ] || [ "$dir" = right ]; then
      d1=$(abs "$c1x" "$c2x"); p1=$(abs "$c1y" "$c2y")
    else
      d1=$(abs "$c1y" "$c2y"); p1=$(abs "$c1x" "$c2x")
    fi
    say "Desplazamiento base: ${d1}px (perpendicular ${p1}px)"
  else
    walk_seg "$A" "$dir" "$n"
  fi
  sleep 0.3
  case "$dir" in
    up) row=$((row-1*n)) ;; down) row=$((row+1*n)) ;;
    left) col=$((col-1*n)) ;; right) col=$((col+1*n)) ;;
  esac
  # Centra los DOS ejes en la casilla final del tramo: el undershoot a lo
  # largo del eje deja el cuadrado montado en el borde de la esquina y el
  # siguiente sostén enreda contra la pared diagonal (bug del intento 4).
  center_cell "$col" "$row" "seg$i" both || exit 1
  i=$((i+1))
done
# Último tramo completado: centrar Ana entero en la casilla del Núcleo.
center_cell 15 9 core both || exit 1
sleep 1.0   # Ana está en el Núcleo: recoge los cristales que ya nacieron

# == Recogida: el HUD de Ana debe marcar >= 2 cristales =================
# Dos fuentes independientes que se refutan entre sí:
#   (a) OCR del contador (texto cian de alto contraste, región de pantalla
#       (0,60)-(300,96)). El OCR a veces muerde la PALABRA («Cristaless»,
#       sin dos puntos) pero acierta el dígito; la única cifra de la región
#       es el contador, así que se extrae la primera serie de dígitos;
#   (b) escaneo de píxeles cian del HUD confirma que el cliente lo dibujó
#       de verdad (región y68-95, x4-170; el Núcleo y los cristales están
#       en y~260, fuera de la región).
say "Esperando «Cristales: N>=2» en el HUD de Ana"
carried=0
for _ in $(seq 1 16); do
  shot "03-poll.png"
  n=$(ocr "03-poll.png" 0 0 24 300 60 | grep -oE '[0-9]+' | head -1)
  cyan=$(python3 - "$CAP/03-poll.png" <<'PY'
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert('RGB')
px = im.load()
c = 0
for y in range(68, 95):
    for x in range(4, 170):
        r, g, b = px[x, y]
        if abs(r - 70) <= 50 and abs(g - 224) <= 50 and abs(b - 255) <= 45:
            c += 1
print(c)
PY
)
  if [ -n "$n" ] && [ "$n" -ge 2 ] && [ "$cyan" -gt 50 ]; then
    carried=$n
    break
  fi
  [ -n "$n" ] && say "  (HUD marca $n; cian=${cyan}px; esperando más)"
  sleep 0.8
done
[ "$carried" -ge 2 ] && ok "recogida: HUD marca «Cristales: $carried» (cian ${cyan}px)" \
    || { bad "recogida: el HUD nunca marcó >= 2 cristales"; exit 1; }

# == Glow (RF-13) visible en la OTRA ventana: halo de Ana en Luis ========
# radio para n=2 (70 px) y n=3 (82 px); se barre 85 px y se exige área.
shot "04-glow.png"
read -r _ gx gy <<< "$(ana_centroid "04-glow.png")"
g_lui=$(scan glow "04-glow.png" 768 36 "$gx" "$gy" 85)
say "Halo de brillo alrededor de Ana (vista de Luis): ${g_lui}px"
if [ "$g_lui" -gt 2000 ]; then
  ok "glow: halo visible en la ventana de Luis (n=$carried)"
else
  bad "glow: halo insuficiente (${g_lui} <= 2000 px)"
fi

# === Medición CON botín: tramo MEASURE ================================
# Sostén = el MISMO t_base que la medición base, salvo que el tramo MEASURE
# sea corto: se acota para que el avance con botín (más lento) no llegue a
# la pared del final del tramo — si d2 se recortaría contra un muro, el
# ratio daría un falso negativo. El ratio se calcula como VELOCIDAD
# (d2/t_meas)/(d1/t_base), así es correcto aunque t_meas != t_base.
t_meas=$(awk -v tb="$t_base" -v run="$mrun" -v n="$carried" -v s=3.4 'BEGIN{
  cap=(run-0.5)*(1+0.15*n)/s; printf "%.2f", (tb<cap)?tb:cap}')
say "Medición con botín: sostén ${t_meas}s hacia $mdir (tramo de ${mrun} celdas)"
shot "05-post-a.png"
read -r _ p1x p1y <<< "$(ana_centroid "05-post-a.png")"
hold "$A" "$(keyof "$mdir")" "$t_meas"
sleep 0.6
shot "05-post-b.png"
read -r _ p2x p2y <<< "$(ana_centroid "05-post-b.png")"
if [ "$mdir" = left ] || [ "$mdir" = right ]; then
  d2=$(abs "$p1x" "$p2x"); p2=$(abs "$p1y" "$p2y")
else
  d2=$(abs "$p1y" "$p2y"); p2=$(abs "$p1x" "$p2x")
fi
say "Desplazamiento con botín: ${d2}px (perpendicular ${p2}px)"
ratio=$(awk -v d2="$d2" -v t2="$t_meas" -v d1="$d1" -v t1="$t_base" 'BEGIN{if(d1<=0||t1<=0||t2<=0){print "0"}else printf "%.3f", (d2/t2)/(d1/t1)}')
sp1=$(awk -v a="$d1" -v t="$t_base" 'BEGIN{printf "%.1f", a/t}')
sp2=$(awk -v a="$d2" -v t="$t_meas" 'BEGIN{printf "%.1f", a/t}')
say "Velocidades: base ${sp1}px/s, con $carried cristales ${sp2}px/s (ratio $ratio)"
# Esperado: n=2 -> 0.769; n=3 -> 0.690; n=4 -> 0.625. Banda con ruido.
if awk -v r="$ratio" -v d="$d1" -v p="$p2" 'BEGIN{exit !(d>=60 && p<=12 && r>=0.55 && r<=0.85)}'; then
  ok "velocidad: con botín la velocidad baja visiblemente (ratio $ratio)"
else
  bad "velocidad: ratio $ratio fuera de [0.55,0.85] (d1=${d1}px, perp=${p2}px)"
fi

shot "06-final.png"
say "Resumen: FAIL=$FAIL (capturas en $CAP)"
exit "$FAIL"
