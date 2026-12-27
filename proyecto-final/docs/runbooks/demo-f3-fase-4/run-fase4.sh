#!/usr/bin/env bash
# Recorrido vivo del DoD de F3 fase 4 (PROMPT-F3 §Fase 4):
# «romper bloques suelta bonus, se recoge y el efecto se ve».
#
# Escenario: modo SOLO (Xvfb :95; una ventana 768x448 en x=0, y=36).
#   Ana (SHOOTER) en el mapa fijo vault01 con semilla fija 12345.
#
# Por qué solo: es determinista. El EnergyCore llena el tope de cristales
# sueltos (8) a los ~48 s de tiempo de juego; con el tope lleno el consumo
# de Random queda CONGELADO y el schedule de drops de bloques es predecible
# (lo verifica la sonda headless PlanFase4, compilada y corrida al inicio):
# el primer bloque del norte que se rompe suelta CAMUFLAJE — el único efecto
# de fase 4 visible en pantalla (el héroe se dibuja translúcido α=0.35,
# RF-20). La integración «un guardia NO detecta al camuflado» no tiene
# guardias en solo (decisión de fase 3: solo Room.startMatch spawnea);
# está cubierta por WorldBonusTest.unGuardiaNoDetectaAlCamufladoPorBonus.
#
# Cadena de verificación:
#   0. Selección de clase (RF-04): el cyan del SHOOTER en el spawn.
#   1. Tras la espera, cristales en el Núcleo (EnergyCore ticks; el consumo
#      de Random ya ocurrió y quedó congelado en el tope).
#   2. Ana camina a la celda de disparo del plan (down:1;left:1).
#   3. Dispara (J): el bloque se rompe y aparece el bonus CAMUFLAJE
#      (#9fb8cc) en la casilla (RF-18: drop con semilla fija).
#   4. Ana la pisa: el bonus desaparece (recogida) y ella se dibuja
#      translúcida — el centro de su cuadrado casa con el blend
#      0.35×cyan + 0.65×piso ≈ #2b6983 (RF-19/20: el efecto se ve).
#   5. A los 5 s el camuflaje caduca: recupera el cyan opaco
#      (RF-19: duración de CAMOUFLAGE_DURATION_SECONDS).
#
# Pré-requisito: `mvn -q verify` (o al menos package) antes de correrlo.
# Uso: bash docs/runbooks/demo-f3-fase-4/run-fase4.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
F2="$HERE/../demo-f2-fase-5"
WORK="${FASE4_WORK:-$HOME/.local/share/crystalheist/f3-fase-4}"
CAP="$HERE/capturas"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
XD="$F2/xd.py"
SCAN="$HERE/../demo-f3-fase-1/scan_fase1.py"
MAPA="$PROJ/core/src/main/resources/maps/vault01.txt"
SEED=12345
ESPERA=52          # ≥48 s de juego para llenar el tope de cristales (8)
SPD_ANA=4.5        # SHOOTER_BASE_SPEED (celdas/s)
export DISPLAY=:95
mkdir -p "$WORK" "$CAP"
FAIL=0
trap stop_all EXIT

# Colores (GameView.Palette): cyan del SHOOTER (= CRYSTAL), bonus camuflaje
# y el blend del camuflaje 0.35×(70,224,255)+0.65×(28,41,64) ≈ (43,105,131).
CYAN=46e0ff
CAMO=9fb8cc
BLEND=2b6983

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
  setsid Xvfb :95 -screen 0 1024x520x24 -nolisten tcp \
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
hold()  { # hold <wid> <tecla> <segundos> — UN solo proceso xd (atómico)
  local ms=$(awk -v s="$3" 'BEGIN{printf "%d", s*1000}')
  python3 "$XD" key "$1" "$2" "$ms" 1 >/dev/null
}
shot() { import -window root "$CAP/$1"; }
keyof() { case "$1" in up) echo w ;; down) echo s ;; left) echo a ;; right) echo d ;; esac; }
# centroid <png> <hex> <tol> <x0> <y0> <x1> <y1> (coords de ventana; wy=36 fijo)
# Imprime "count cx cy". Región con clamp dentro de la imagen.
ctr() {
  python3 "$SCAN" centroid "$CAP/$1" 0 36 "$2" "$3" "$4" "$5" "$6" "$7" 2>/dev/null
}
ctrn() { ctr "$@" | awk '{print $1}'; }
# borders <png> <x0> <y0> <x1> <y1>: píxeles casi negros (bordes oscuros que
# el cliente dibuja alrededor de cada cristal suelto; la casilla del Núcleo
# es color CRYSTAL y no aporta negro).
borders() {
  python3 "$SCAN" borders "$CAP/$1" 0 36 "$2" "$3" "$4" "$5" 2>/dev/null
}

# ======================================================================
# Sonda headless: plan determinista del recorrido (mismo seed y espera)
# ======================================================================
say "Sonda PlanFase4: mapa vault01, semilla $SEED, espera ${ESPERA}s"
[ -d "$PROJ/core/target/classes" ] || { bad "core/target/classes no existe: corre mvn verify"; exit 1; }
[ -f "$MAPA" ] || { bad "no está $MAPA"; exit 1; }
"$JAVAC" -cp "$PROJ/core/target/classes" -d "$WORK" "$HERE/PlanFase4.java" || { bad "compila PlanFase4"; exit 1; }
"$J" -cp "$PROJ/core/target/classes:$WORK" PlanFase4 "$MAPA" "$SEED" "$ESPERA" > "$WORK/plan.txt" 2>"$WORK/plan.err" \
  || { bad "sonda: $(tail -1 "$WORK/plan.err")"; exit 1; }
cat "$WORK/plan.txt"

plan_get() { awk -v k="$1" '$1==k{print $2; exit}' "$WORK/plan.txt"; }
plan_line() { awk -v k="$1" '$1==k{print $2, $3; exit}' "$WORK/plan.txt"; }
CRISTALES=$(plan_get CRISTALES)
DROP_NOMBRE=$(plan_get DROP_NOMBRE)
DROP_TIPO=$(plan_get DROP_TIPO)
read -r CRATE_C CRATE_R <<<"$(plan_line CRATE)"
read -r FIRE_C FIRE_R <<<"$(plan_line FIRE_CELL)"
FACING=$(plan_get FACING)
PATH_SEGS=$(plan_get PATH)
read -r SPAWN_X SPAWN_Y <<<"$(plan_line ANA_SPAWN_IMG)"
read -r CORE_X CORE_Y <<<"$(plan_line CORE_IMG)"
read -r FIRE_X FIRE_Y <<<"$(plan_line ANA_FIRE_IMG)"
read -r BONUS_X BONUS_Y <<<"$(plan_line BONUS_IMG)"
read -r CAMO_X CAMO_Y <<<"$(plan_line CAMO_IMG)"

[ "$CRISTALES" = "8" ] \
  && ok "tope de cristales lleno ($CRISTALES): consumo de Random congelado" \
  || { bad "espera insuficiente: $CRISTALES cristales sueltos (esperaba 8)"; exit 1; }
if [ "$DROP_NOMBRE" != "CAMOUFLAGE" ]; then
  bad "el plan predice drop $DROP_NOMBRE (tipo $DROP_TIPO), no CAMOUFLAGE: el recorrido no puede verificar el efecto visible"
  exit 1
fi
ok "plan: bloque ($CRATE_C,$CRATE_R) suelta CAMOUFLAGE; disparo desde ($FIRE_C,$FIRE_R) mirando $FACING"

# Regiones de escaneo (coords de ventana, margen generoso). El check 0 usa
# margen asimétrico: el HUD (texto cyan de clase y barra de vida) vive en
# los ~20 px superiores de la ventana y no debe ensuciar la cuenta.
CAMO_X0=$((CAMO_X-24)); CAMO_Y0=$((CAMO_Y-16)); CAMO_X1=$((CAMO_X+24)); CAMO_Y1=$((CAMO_Y+42))

# ======================================================================
# Lanzar el cliente en modo solo y elegir clase (RF-04)
# ======================================================================
say "Cliente en modo solo (Xvfb :95)"
start_xvfb
A=$(launch_client "client-Ana.log" --mode solo --name Ana) || exit 1
place "$A" 0
sleep 1.2
# Pantalla de selección: cursor en la carta 0 = SHOOTER (HeroClass.values()).
press "$A" j
sleep 1.5
shot "00-mundo.png"
n=$(ctrn "00-mundo.png" "$CYAN" 25 $((SPAWN_X-30)) $((SPAWN_Y-20)) $((SPAWN_X+30)) $((SPAWN_Y+30)))
[ "$n" -gt 100 ] \
  && ok "Check 0: Ana (SHOOTER cyan) visible en el spawn ($n px)" \
  || bad "Check 0: sin héroe en el spawn (cyan=$n)"

# ======================================================================
# Espera: los cristales llenan el tope y congelan el RNG
# ======================================================================
say "Espera ${ESPERA}s: el EnergyCore llena el tope de cristales (8)"
sleep $((ESPERA / 2))
shot "01-espera-mitad.png"
sleep $((ESPERA - ESPERA / 2))
shot "02-espera-fin.png"
# La casilla del Núcleo se pinta CRYSTAL (cyan), así que la cuenta de cyan no
# distinguiría cristales de Núcleo: se cuentan los bordes oscuros de los
# cristales (cada uno aporta ~90 px; con 8 esperable >400).
n=$(borders "02-espera-fin.png" $((CORE_X-48)) $((CORE_Y-48)) $((CORE_X+48)) $((CORE_Y+48)))
[ "$n" -gt 150 ] \
  && ok "Check 1: cristales sueltos en el Núcleo (bordes oscuros=$n px): el RNG consumió y quedó congelado" \
  || bad "Check 1: sin cristales en el Núcleo (bordes=$n)"

# ======================================================================
# Check 2: Ana camina a la celda de disparo del plan
# ======================================================================
say "Check 2: Ana camina $PATH_SEGS a la celda de disparo ($FIRE_C,$FIRE_R)"
# Los tramos del plan vienen separados por ';' (sin espacios): el bucle los
# convertiría en UNA sola palabra si no se truncan antes. Con "down:1;left:1"
# intacto, ${seg##*:} daba "1;left:1" y el tramo 'left' se perdía en silencio.
for seg in $(echo "$PATH_SEGS" | tr ';' ' '); do
  dir=${seg%%:*}; nseg=${seg##*:}
  t=$(awk -v n="$nseg" -v s="$SPD_ANA" 'BEGIN{printf "%.3f", n/s}')
  hold "$A" "$(keyof "$dir")" "$t"
  sleep 0.3
done
sleep 0.4
shot "03-pos.png"
n=$(ctrn "03-pos.png" "$CYAN" 25 $((FIRE_X-30)) $((FIRE_Y-30)) $((FIRE_X+30)) $((FIRE_Y+30)))
[ "$n" -gt 100 ] \
  && ok "Check 2a: Ana en la celda de disparo (cyan=$n px)" \
  || bad "Check 2a: Ana no está en la celda de disparo (cyan=$n)"
# La cámara centra al héroe en x=384: la cuenta de cyan NO distingue la
# columna. El crate (#7a5c3e, cuadrado sólido de 32×32) debajo de ella sí:
# con la columna correcta llena BONUS±16 (~900 px); una columna de desvío
# deja los crates vecinos apenas bordeando la región (~30 px).
n=$(ctrn "03-pos.png" "7a5c3e" 12 $((BONUS_X-16)) $((BONUS_Y-16)) $((BONUS_X+16)) $((BONUS_Y+16)))
[ "$n" -gt 400 ] \
  && ok "Check 2b: el crate está justo debajo de Ana (marrón=$n px): columna correcta" \
  || bad "Check 2b: Ana no está en la columna del crate (marrón=$n px)"

# ======================================================================
# Check 3: disparo → el bloque se rompe y suelta CAMUFLAJE (RF-18)
# ======================================================================
say "Check 3: mira $FACING y dispara (J): bloque ($CRATE_C,$CRATE_R) → bonus"
press "$A" "$(keyof "$FACING")"   # mira hacia el bloque (el movimiento choca: la mirada sí gira)
sleep 0.3
press "$A" j                      # disparo básico: el proyectil rompe el bloque
sleep 0.6
shot "04-bonus.png"
n=$(ctrn "04-bonus.png" "$CAMO" 35 $((BONUS_X-30)) $((BONUS_Y-30)) $((BONUS_X+30)) $((BONUS_Y+30)))
[ "$n" -gt 20 ] \
  && ok "Check 3: bonus CAMOUFLAGE (#9fb8cc) en la casilla del bloque ($n px) — RF-18 drop determinista" \
  || bad "Check 3: no apareció el bonus camuflaje (px=$n)"
# Control: Ana sigue opaca (el efecto aún no se ha aplicado).
n2=$(ctrn "04-bonus.png" "$CYAN" 25 $((FIRE_X-30)) $((FIRE_Y-30)) $((FIRE_X+30)) $((FIRE_Y+30)))
[ "$n2" -gt 100 ] \
  && ok "Control: Ana sigue opaca antes de recoger ($n2 px cyan)" \
  || bad "Control: Ana no está opaca en la celda de disparo (cyan=$n2)"

# ======================================================================
# Check 4: recogida → el bonus desaparece y Ana se dibuja translúcida
# ======================================================================
say "Check 4: Ana pisa el bonus: recogida + translúcido α=0.35 (RF-19/20)"
hold "$A" "$(keyof "$FACING")" "$(awk -v s="$SPD_ANA" 'BEGIN{printf "%.3f", 1/s}')"  # 1 casilla hacia el bonus
sleep 0.5
shot "05-camuflaje.png"
# Región por DEBAJO del nombre «Ana»: sus bordes antialiasados (blanco sobre
# piso) casan con el filtro CAMO y daban ~22 px falsos en la corrida 1. El
# cuadrado del bonus (y[106,118]) sigue cubierto por completo.
n=$(ctrn "05-camuflaje.png" "$CAMO" 35 $((BONUS_X-30)) $((BONUS_Y-6)) $((BONUS_X+30)) $((BONUS_Y+30)))
[ "$n" -lt 5 ] \
  && ok "Check 4a: el bonus recogido desaparece de la casilla (px=$n)" \
  || bad "Check 4a: el bonus sigue en la casilla (px=$n)"
n=$(ctrn "05-camuflaje.png" "$BLEND" 12 "$CAMO_X0" "$CAMO_Y0" "$CAMO_X1" "$CAMO_Y1")
[ "$n" -ge 200 ] \
  && ok "Check 4b: Ana translúcida — centro de su cuadrado ≈ blend #2b6983 ($n px) — RF-20" \
  || bad "Check 4b: sin blend de camuflaje (px=$n, esperaba ≥200)"
n=$(ctrn "05-camuflaje.png" "$CYAN" 25 "$CAMO_X0" "$CAMO_Y0" "$CAMO_X1" "$CAMO_Y1")
[ "$n" -eq 0 ] \
  && ok "Check 4c: ya no hay cyan opaco en la región (el héroe está oculto)" \
  || bad "Check 4c: queda cyan opaco (px=$n)"

# ======================================================================
# Check 5: a los 5 s el camuflaje caduca (RF-19 duración)
# ======================================================================
say "Check 5: espera 5.5s — el camuflaje caduca y Ana recupera su color"
sleep 5.5
shot "06-expira.png"
n=$(ctrn "06-expira.png" "$BLEND" 12 "$CAMO_X0" "$CAMO_Y0" "$CAMO_X1" "$CAMO_Y1")
[ "$n" -lt 50 ] \
  && ok "Check 5a: el blend de camuflaje desapareció (px=$n)" \
  || bad "Check 5a: sigue el blend de camuflaje (px=$n)"
n=$(ctrn "06-expira.png" "$CYAN" 25 "$CAMO_X0" "$CAMO_Y0" "$CAMO_X1" "$CAMO_Y1")
[ "$n" -gt 100 ] \
  && ok "Check 5b: Ana recupera el cyan opaco (px=$n) — duración de 5 s verificada" \
  || bad "Check 5b: Ana no recuperó su color (cyan=$n)"

say "Recorrido terminado. Capturas en $CAP"
[ "$FAIL" = "0" ] && ok "DoD fase 4 verificado en vivo" || bad "hay checks fallidos"
exit "$FAIL"