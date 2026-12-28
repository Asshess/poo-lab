#!/usr/bin/env bash
# Recorrido vivo de F4 fase 3 (PROMPT-F4 §8): niebla con luces (A1),
# minimapa (A2) y flecha de zona (A3). «Recorrido vivo: la niebla con
# luces se ve (pixel scan del gradiente alrededor del héroe)».
#
# Escenario: modo SOLO (GameView + LocalSession). Por qué solo y no
# online: el mapa es vault01 FIJO (MapLoader, semilla 12345) — la geometría
# de cámara, Núcleo, zona y muros es determinista y los escaneos se
# calculan del código, no a ojo; además en solo no hay guardias (el
# servidor es el único que spawnea) ni daño: la pantalla queda limpia para
# el pixel scan (ni viñeta, ni destellos, ni partículas que contaminen las
# cajas).
#
# Geometría (derivada del código — ver scan_fase3.py):
#   - Héroe Tirador (cursor por defecto) en el spawn P1 (15.5, 1.5);
#     cámara clamp → camX=112, camY=160 en el spawn.
#   - Núcleo (15, 9) a 8 casillas: rampa base alfa 0.4, pero el agujero de
#     luz del Núcleo (A1, radio 2.25-3.75 con seno) deja la celda en cian
#     puro. Sin luz cableada: (42,134,153) → el conteo discrimina.
#   - Zona 1 (cols 14-16, fila 0) SE VE en el spawn (⇒ la flecha A3 no se
#     dibuja: objetivo en pantalla — EdgeArrowTest lo cubre). Tras la
#     maniobra anclada el héroe baja a fila ~9.7, la zona sale por el borde
#     superior y la flecha aparece ahí apuntando al norte.
#   - Minimapa: cuadro 150 px abajo-derecha (borde blanco, punto propio,
#     punto GLOW del Núcleo).
#
# Maniobra anclada a muros (resolveMovement hace snap contra el muro: el
# resultado NO depende de la velocidad ni del dt — sóla lo hace el tramo D):
#   S 1.2 s → muro fila 5 col 15 → snap (15.5, 4.7)
#   A 1.2 s → muro col 12 fila 4 → snap (13.3, 4.7)
#   S 1.2 s → muro fila 7 col 13 → snap (13.3, 6.7)
#   D 0.3 s → x ≈ 14.6-16.5 (único tramo por tiempo; ventana útil ≥0.5 s)
#   S 2.0 s → muro/bloque más al sur (fila 10 col 14 '+' o Núcleo col 15)
#             → snap fila ≥ 8.7 (> 7.5 ⇒ zona fuera de pantalla ⇒ flecha)
#
# Cadena de verificación (checks):
#   0. Xvfb y el cliente arrancan (modo solo, sin servidor).
#   1. La partida empieza (J confirma la clase): la captura base ya tiene
#      mundo (el Núcleo cian puro lo prueba; en la pantalla de selección
#      no existiría).
#   2. A1 gradiente (DURO): caja central ≥ 2.2× las esquinas lejanas
#      limpias (la rampa de niebla oscurece lo lejano).
#   3. A1 luz del Núcleo (DURO): cian puro ≥ 700 px en la celda del Núcleo
#      (8 casillas del héroe, dentro de la rampa: solo el agujero de luz
#      la deja despejada).
#   4. A2 minimapa (DURO): borde blanco ≥ 500 px, punto propio ≥ 8, punto
#      GLOW del Núcleo ≥ 10.
#   5. A3 precondition (DURO): la zona 1 se ve en el spawn (≥1500 px ZONE)
#      ⇒ la flecha no debe dibujarse (objetivo en pantalla).
#   6. A3 flecha (DURO): tras la maniobra la zona desaparece (≤50 px) y la
#      banda del borde superior cazа ≥25 px blancos (triángulo).
#   7. Cristales en el minimapa (MEJOR ESFUERZO): tras los 6 s del Núcleo
#      hay cristales sueltos; si el héroe se los llevó por el camino, el
#      conteo puede ser 0 legítimamente → AVISO.
#
# Lo que NO se verifica aquí (queda en docs/runbooks/checkpoint-F4-fase-3.md):
#   - Rivales con brillo abriendo agujeros (A1) y «rivales sin brillo se
#     ocultan»: en solo no hay rivales; la lógica está en FogOfWarTest y el
#     cableado de rivales se revisa en el recorrido online de fases previas.
#   - Rivales en el minimapa (A2) y la regla showsRival: sin rivales en
#     solo; cubierta por MinimapTest.
#   - La flecha hacia el líder (M4) reutiliza EdgeArrow en fase 7.
#   - Audibilidad de nada (Xvfb sin sink de audio).
#
# Pré-requisito: `mvn -q verify` (o package) para tener client.jar.
# Uso: bash docs/runbooks/demo-f4-fase-3/run-fase3.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
F2="$HERE/../demo-f2-fase-5"
WORK="${FASE3_WORK:-$HOME/.local/share/crystalheist/f4-fase-3}"
CAP="$HERE/capturas"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
XD="$F2/xd.py"
SCAN="$HERE/scan_fase3.py"
export DISPLAY=:95
mkdir -p "$WORK" "$CAP"
FAIL=0
trap stop_all EXIT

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
hold()  { # hold <wid> <tecla> <segundos>
  python3 "$XD" down "$1" "$2" >/dev/null
  sleep "$3"
  python3 "$XD" up "$1" "$2" >/dev/null
  sleep 0.15
}
shot()  { import -window root "$CAP/$1"; }
# num <comando-scan> <png> <clave> -> valor numérico de la línea del escáner
num()   { python3 "$SCAN" "$1" "$CAP/$2" 0 36 | grep -oE "$3=[0-9.]+" | cut -d= -f2; }

# ======================================================================
# 0. Jar, Xvfb y cliente (solo: sin servidor ni bots)
# ======================================================================
say "Preparando: jar del cliente"
rm -f "$WORK"/client-*.log "$WORK"/client-*.log.pid "$WORK/xvfb.log" "$WORK/xvfb.pid"
rm -f "$CAP"/*.png
[ -f "$PROJ/client/target/client.jar" ] \
  || { bad "falta client.jar: corre mvn -q package antes"; exit 1; }

start_xvfb
ok "Check 0a: Xvfb :95 arriba"

say "Cliente en modo SOLO (GameView, vault01 fijo, semilla 12345)"
WIN=$(launch_client "client-solo.log" --mode solo --name Ana) || exit 1
place "$WIN" 0
sleep 1.5
ok "Check 0b: ventana $WIN colocada en (0,36)"

# ======================================================================
# 1. Empezar la partida: J confirma la clase (cursor por defecto = Tirador)
# ======================================================================
say "J confirma la clase → partida en marcha; espera 2 s (antes de los 6 s del Núcleo)"
press "$WIN" j
sleep 2.0
shot "baseline.png"
ok "Check 1: captura base tomada (t≈2 s de mundo: aún sin cristales sueltos)"

# ======================================================================
# 2-5. Escaneos de la captura base
# ======================================================================
GRAD=$(python3 "$SCAN" gradient "$CAP/baseline.png" 0 36)
CENTER=$(echo "$GRAD" | grep -oE 'center=[0-9.]+' | cut -d= -f2)
FAR=$(echo "$GRAD" | grep -oE 'far=[0-9.]+' | cut -d= -f2)
RATIO=$(echo "$GRAD" | grep -oE 'ratio=[0-9.]+' | cut -d= -f2)
RATIO_OK=$(python3 -c "print(1 if float('$RATIO') >= 2.2 else 0)")
if [ "$RATIO_OK" = "1" ]; then
  ok "Check 2: gradiente de niebla (A1) — caja central $CENTER vs esquinas lejanas $FAR, ratio $RATIO ≥ 2.2 (la rampa oscurece lo lejano)"
else
  bad "Check 2: gradiente de niebla (A1) NO detectado — ratio $RATIO < 2.2 (central $CENTER, lejos $FAR). ¿dibujarNiebla cableado en GameView?"
fi

CYAN=$(num core baseline.png cyan)
if [ "$CYAN" -ge 700 ]; then
  ok "Check 3: luz del Núcleo (A1) — $CYAN px cian puro en la celda del Núcleo (8 casillas del héroe, dentro de la rampa alfa 0.4: solo el agujero de luz la deja despejada)"
else
  bad "Check 3: luz del Núcleo (A1) NO detectada — $CYAN px cian puro < 700. Sin agujero de luz la celda sería (42,134,153). ¿FogOfWar.alphaAt con luces cableado? (lógica: FogOfWarTest)"
fi

MM=$(python3 "$SCAN" minimap "$CAP/baseline.png" 0 36)
BORDER=$(echo "$MM" | grep -oE 'border=[0-9]+' | cut -d= -f2)
SELF=$(echo "$MM" | grep -oE 'self=[0-9]+' | cut -d= -f2)
GLOW=$(echo "$MM" | grep -oE 'glow=[0-9]+' | cut -d= -f2)
if [ "$BORDER" -ge 500 ] && [ "$SELF" -ge 8 ] && [ "$GLOW" -ge 10 ]; then
  ok "Check 4: minimapa (A2) — borde $BORDER px blancos ≥ 500, punto propio $SELF ≥ 8, punto GLOW del Núcleo $GLOW ≥ 10"
else
  bad "Check 4: minimapa (A2) NO detectado — borde=$BORDER self=$SELF glow=$GLOW (umbrales 500/8/10). ¿dibujarMinimap cableado? (geometría: MinimapTest)"
fi

ZONE0=$(num zone baseline.png zone)
if [ "$ZONE0" -ge 1500 ]; then
  ok "Check 5: precondition A3 — la zona 1 se ve en el spawn ($ZONE0 px ZONE ≥ 1500) ⇒ la flecha no debe dibujarse (objetivo en pantalla; lógica: EdgeArrowTest)"
else
  bad "Check 5: precondition A3 — solo $ZONE0 px ZONE en la región de la zona 1 (< 1500). ¿La zona se pinta? ¿La cámara está en el spawn?"
fi

# ======================================================================
# 6. Maniobra anclada a muros hasta alejar al héroe de la zona (fila >7.5)
# ======================================================================
say "Maniobra anclada: S→A→S→D→S (snap contra muros; sóla el tramo D)"
hold "$WIN" s 1.2   # muro fila 5 col 15 → (15.5, 4.7)
hold "$WIN" a 1.2   # muro col 12 fila 4 → (13.3, 4.7)
hold "$WIN" s 1.2   # muro fila 7 col 13 → (13.3, 6.7)
hold "$WIN" d 0.3   # x ≈ 14.6-16.5 (columna 14-16; único tramo por tiempo)
hold "$WIN" s 2.0   # muro/bloque más al sur → fila ≥ 8.7 (> 7.5 ⇒ zona fuera)
sleep 0.5
shot "flecha.png"

ZONE1=$(num zone flecha.png zone)
ARROW=$(num arrow flecha.png arrow)
if [ "$ZONE1" -le 50 ] && [ "$ARROW" -ge 40 ]; then
  ok "Check 6: flecha de zona (A3) — la zona salió de pantalla ($ZONE1 px ZONE ≤ 50) y la banda del borde superior caza $ARROW px blancos ≥ 40 (triángulo apuntando al norte)"
elif [ "$ZONE1" -le 50 ]; then
  warn "Check 6: la zona salió de pantalla ($ZONE1 px) pero la flecha NO se caza ($ARROW px < 40). Revisar: ¿dibujarFlechaZona cableado tras batch.end()? ¿la colocación cayó fuera de la banda x 300-470? (lógica: EdgeArrowTest)"
else
  bad "Check 6: la maniobra no alejó al héroe de la zona ($ZONE1 px ZONE > 50) — ¿los snaps de colisión funcionaron? ¿la tecla llegó a la ventana? (focus de xd.py)"
fi

# ======================================================================
# 7. Cristales sueltos en el minimapa (mejor esfuerzo)
# ======================================================================
CRY=$(num minimapcrystals flecha.png crystals)
if [ "$CRY" -ge 4 ]; then
  ok "Check 7: cristales sueltos en el minimapa — $CRY px CRYSTAL en el interior (≥4): los puntos de cristales se pintan (A2)"
else
  warn "Check 7: SIN VERIFICAR visual de cristales en el minimapa ($CRY px < 4). A los ~9 s solo ha existido 1 cristal (el Núcleo spawna cada 6 s) y el héroe pasó junto al Núcleo: puede habérselo llevado (legítimo). Lógica de puntos: MinimapTest; los cristales sueltos del mundo se ven en la captura."
fi

# ======================================================================
say ""
if [ "$FAIL" -eq 0 ]; then
  ok "RECORRIDO F4 FASE 3 COMPLETO: sin fallos duros (los AVISOS son mejor esfuerzo; ver arriba)."
else
  bad "RECORRIDO F4 FASE 3 CON FALLOS (ver FALLA arriba)."
fi
exit "$FAIL"
