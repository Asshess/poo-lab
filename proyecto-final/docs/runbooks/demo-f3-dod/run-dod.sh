#!/usr/bin/env bash
# Recorrido vivo del DoD de F3 (PROMPT-F3 §Fase 8; plan 03, DoD de F3:
# «una partida completa de Extracción con 3 jugadores, guardias, bonus y
# pantalla de ganador. Si esto está, el proyecto ya aprueba»).
#
# Escenario (UNA sala, 3 jugadores — modo online: la sala spawnea guardias,
# Room.startMatch llama a world.spawnInitialGuards()):
#   Bot A/B — QuickPlay: A crea la sala CODE1, B la encuentra (misma).
#             Juegan de verdad: BFS a cristales, depósito en su zona y
#             disparo a guardias a ≤4.5 celdas.
#   Ana     — cliente gráfico (Xvfb :95, ventana 768x448 en x=0, y=36):
#             entra con QuickPlay (ENTER), se lista (R), observa la
#             partida desde su spawn y recibe la pantalla de ganador.
#
# Cadena de verificación (checks):
#   0. El servidor arranca.
#   1. A y B en la misma sala (QuickPlay); Ana entra y la partida arranca
#      con 3 jugadores (log del servidor) y MATCHSTART a los bots.
#   2. Guardias en el mundo: latido HB con guards=≥2 (GUARD_INITIAL_COUNT).
#   3. Cristales: EV CRYSTAL_PICKED ≥1 y al menos un DEPOSITADO (o un EV
#      CRYSTAL_DEPOSITED) — el bucle completo recoger→depositar (RF-11/13).
#   4. Bonus: EV BONUS_SPAWNED ≥1 (drop 25 % de bloques rotos, RF-18). El
#      drop es probabilístico: con pocos bloques rotos, 0 bonus es el
#      comportamiento esperado (P(0|k)=0.75^k) → AVISO calibrado; solo
#      FALLA con ≥20 bloques rotos y 0 bonus (P≈0.3 %: regresión real).
#   4b. IA de guardias en acción: EV GUARD_ALERTED ≥1 y GUARD_LOST_TARGET
#       (el servidor los difunde cuando un guardia detecta o pierde al
#       héroe: patrulla→perseguición→búsqueda funcionando en vivo).
#   5. MatchEnd con 3 ids (A, B y Ana) y «partida terminó» en el log.
#   6. Pantalla de ganador de Ana: GLOW en la franja del título
#      («¡GANÓ X!»), OCR «revancha» y WHITE en la tabla de stats.
#   7. Visuales de partida (MEJOR ESFUERZO): 24 capturas cada 10 s con el
#      partido en curso, escaneando píxeles GUARD y BONUS_* (sin el
#      CAMUFLAGE: su gris #9fb8cc casa con los neutros de la niebla,
#      medido 443 px de falsos positivos) fuera de la franja del HUD.
#      Si no aparece ninguno, se reporta SIN VERIFICAR visual: la evidencia
#      sólida de guardias/bonus son los checks 2, 4, 4b y 4 (eventos).
#
# Lo que NO se verifica aquí (queda en docs/runbooks/checkpoint-F3-fase-8.md):
#   - La niebla de guerra y los signos «!»/«?» de guardia en vivo: la niebla
#     ya se verificó en fase 6 (runbook demo-f3-fase-6, check 1); los signos
#     dependen de cazar un guardia cerca de Ana (mejor esfuerzo aquí).
#   - El camuflaje/booster/súbita en vivo: cubiertos por tests de dominio
#     (fase 4-6) y por los EV que el bot registra si ocurren.
#   - La revancha JUGADA: verificada en fase 7 (runbook demo-f3-fase-7).
#
# Pré-requisito: `mvn -q package -DskipTests` (server.jar y client.jar) y
# `core/target/classes` (para compilar el bot) antes de correrlo.
# Uso: bash docs/runbooks/demo-f3-dod/run-dod.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
F2="$HERE/../demo-f2-fase-5"
F36="$HERE/../demo-f3-fase-6"
WORK="${FASE_DOD_WORK:-$HOME/.local/share/crystalheist/f3-dod}"
CAP="$HERE/capturas"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
XD="$F2/xd.py"
OCRP="$F2/ocr_region.py"
SCAN="$F36/scan_fase6.py"
BOT="$HERE/BotDod.java"
PORT=5558
export DISPLAY=:95
mkdir -p "$WORK" "$CAP"
FAIL=0
trap stop_all EXIT

# Colores (GameView.Palette): GUARD del cuerpo de los guardias (#ff4d5e);
# BONUS_* de los bonus del mapa (placeholders del arte final); GLOW del
# título «¡GANÓ X!» y de la franja de revancha; WHITE de la tabla de stats.
GLOW=a8f3ff
WHITE=e8f4ff
CRYSTAL=46e0ff
GUARD=ff4d5e
BONUS_HEALTH=52e07c
BONUS_BOOSTER=f5e663
BONUS_SUPERCHARGER=ff7ad9
BONUS_CAMOUFLAGE=9fb8cc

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
shot() { import -window root "$CAP/$1"; }
# cnt <png> <hex> <tol> <x0> <y0> <x1> <y1> — coords relativas a la ventana.
cnt() { python3 "$SCAN" count "$CAP/$1" 0 36 "$2" "$3" "$4" "$5" "$6" "$7"; }
ocr() { python3 "$OCRP" "$CAP/$1" 0 36 "$2" "$3" "$4" "$5" 2>/dev/null; }

start_bot() { # start_bot <letra> <quick|create>
  local letra="$1" accion="$2"
  # shellcheck disable=SC2086
  "$J" -cp "$PROJ/core/target/classes:$WORK" BotDod localhost "$PORT" \
      "$letra" "$accion" \
      >"$WORK/bot$letra.log" 2>&1 </dev/null &
  echo "$!" > "$WORK/bot$letra.log.pid"
}

# Marcas de fallo de cualquier bot (un bot que sale mal contamina el resto
# del recorrido: se falla sin gastar el timeout completo).
fail_marks() {
  grep -hE 'TIMEOUT_BOT|READER_END|SIN_MATCHEND|ERROREMSG|TIMEOUT_MATCHSTART' \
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
me_ids()    { grep -E '^MATCHEND' "$WORK/bot$1.log" | head -1 | grep -oE 'ids=[0-9,]+' | cut -d= -f2 | tr ',' ' '; }
me_winner() { grep -E '^MATCHEND' "$WORK/bot$1.log" | head -1 | grep -oE 'winner=[0-9-]+' | cut -d= -f2; }

# Cuenta una marca EV en los logs de A y B (ambos bots ven los mismos
# eventos: el servidor los difunde a toda la sala).
ev_count() { grep -hc "^EV $1 " "$WORK/botA.log" "$WORK/botB.log" 2>/dev/null | awk '{s+=$1} END{print s+0}'; }

# ======================================================================
# 0. Jars, sonda, Xvfb y servidor
# ======================================================================
say "Preparando jars y compilando la sonda BotDod"
# Logs de la corrida anterior: fail_marks vigila TODOS los bot*.log en cada
# wait_bot, y un READER_END rancio de una corrida previa mata el check 1 en
# el primer segundo. server.log y xvfb.log no hace falta borrarlos: el
# redirect al lanzarlos los trunca.
rm -f "$WORK"/bot*.log "$WORK"/bot*.log.pid "$WORK"/client-*.log "$WORK"/client-*.log.pid
[ -f "$PROJ/server/target/server.jar" ] && [ -f "$PROJ/client/target/client.jar" ] \
  || { bad "faltan jars: corre mvn -q package antes"; exit 1; }
[ -d "$PROJ/core/target/classes" ] || { bad "core/target/classes no existe: corre mvn verify"; exit 1; }
"$JAVAC" -cp "$PROJ/core/target/classes" -d "$WORK" "$BOT" \
  || { bad "compila BotDod"; exit 1; }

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
ok "Check 0: el servidor arrancó — $(grep -oE 'escuchando.*' "$WORK/server.log" | head -1)"

# ======================================================================
# 1. A y B por QuickPlay → misma sala; Ana entra y se lista
# ======================================================================
say "Bots A y B: QuickPlay (A crea la sala; B la encuentra)"
start_bot A quick
wait_bot A '^SALA code=' 30 "A entró por QuickPlay" || exit 1
CODE1=$(sala_code A); A_ID=$(bot_id A)
[ -n "$CODE1" ] && [ -n "$A_ID" ] || { bad "A no reportó sala/id"; exit 1; }
start_bot B quick
wait_bot B '^SALA code=' 30 "B entró por QuickPlay" || exit 1
CODE1B=$(sala_code B); B_ID=$(bot_id B)
if [ "$CODE1" = "$CODE1B" ]; then
  ok "Check 1a: QuickPlay agrupó a A y B en la sala $CODE1 (ids A=$A_ID B=$B_ID)"
else
  bad "Check 1a: QuickPlay no los agrupó (A=$CODE1 B=$CODE1B)"
fi

say "Ana: cliente online en Xvfb → menú de salas"
AWIN=$(launch_client "client-Ana.log" --mode online --host localhost --port "$PORT" --name Ana) || exit 1
place "$AWIN" 0
sleep 2.5

say "Ana: ENTER (QuickPlay) → entra a la sala $CODE1; R (lista)"
press "$AWIN" enter
sleep 2.5
press "$AWIN" r
wait_bot A '^MATCHSTART' 60 "la partida de $CODE1 empezó" || exit 1
grep -q "sala $CODE1: partida empezó con 3 jugadores" "$WORK/server.log" \
  && ok "Check 1b: la sala $CODE1 empezó con 3 jugadores (A, B y Ana)" \
  || bad "Check 1b: el servidor no reporta 3 jugadores: $(grep -E "sala $CODE1" "$WORK/server.log" | head -2)"

# ======================================================================
# 2. Guardias en el mundo (HB guards=≥2; GUARD_INITIAL_COUNT=2)
# ======================================================================
say "Esperando el primer latido con el nº de guardias del snapshot"
wait_bot A 'guards=[2-9]' 60 "guardias en el mundo (HB guards≥2)" \
  && ok "Check 2: guardias en el mundo — $(grep -oE 'guards=[0-9]+' "$WORK/botA.log" | tail -1) (inicial: 2, escalan +1/90 s hasta 4)" \
  || bad "Check 2: ningún latido reportó guardias (esperaba guards≥2): $(grep -h '^HB' "$WORK/botA.log" | tail -1)"

# ======================================================================
# 7 (parcial). Capturas visuales de la partida — mejor esfuerzo
# ======================================================================
# Se toman DURANTE la partida (cada 10 s, hasta 24) y se escanean al final.
# Región fuera de la franja del HUD (filas 0-55): la barra de vida se tiñe
# de GUARD con HP ≤ 1/3 y contaminaría el escaneo. La niebla (radio lleno
# 6 casillas, fase 6) oscurece lo lejano: solo lo cercano a Ana casa con
# el color exacto (tol 30) — de ahí que esto sea mejor esfuerzo.
say "Capturando la partida cada 10 s (hasta que termine o 24 capturas)"
NCAP=0
for i in $(seq 1 24); do
  if grep -q '^MATCHEND' "$WORK/botA.log" 2>/dev/null; then
    say "  la partida terminó tras $NCAP capturas"
    break
  fi
  fm=$(fail_marks)
  if [ -n "$fm" ]; then bad "capturas: fallo en un bot: $fm"; break; fi
  sleep 10
  shot "partida-$i.png"
  NCAP=$((NCAP + 1))
done
say "  $NCAP capturas tomadas"

# ======================================================================
# 3-5. La partida termina: cristales, bonus, MatchEnd
# ======================================================================
say "Esperando el MatchEnd (la carrera dura ~2-8 min: los bots depositan 10 o corre el límite)"
wait_bot A '^MATCHEND' 660 "la partida terminó" || exit 1
wait_bot B '^MATCHEND' 30 "B registró el MatchEnd" || true

PICKED=$(ev_count CRYSTAL_PICKED)
DEPO_EV=$(ev_count CRYSTAL_DEPOSITED)
DEPO=$(grep -hc '^DEPOSITADO=' "$WORK/botA.log" "$WORK/botB.log" 2>/dev/null | awk '{s+=$1} END{print s+0}')
if [ "$PICKED" -ge 1 ] && { [ "$DEPO" -ge 1 ] || [ "$DEPO_EV" -ge 1 ]; }; then
  ok "Check 3: ciclo de cristales completo — $PICKED recogida(s), $DEPO depósito(s) de bot, $DEPO_EV evento(s) CRYSTAL_DEPOSITED"
else
  bad "Check 3: falta cristales (EV CRYSTAL_PICKED=$PICKED, DEPOSITADO=$DEPO, EV CRYSTAL_DEPOSITED=$DEPO_EV)"
fi

BONUS=$(ev_count BONUS_SPAWNED)
BONPICK=$(ev_count BONUS_PICKED)
BLOCKS=$(ev_count BLOCK_DESTROYED)
# El drop es 25 % por bloque roto (BONUS_DROP_CHANCE): una partida con pocos
# bloques puede legítimamente no generar bonus — P(0 | k bloques) = 0.75^k
# (medido: la corrida de línea base de F4 fase 0 tuvo 2 bloques → 0 bonus,
# comportamiento esperado al 56 %; las corridas 1 y 3 tuvieron 26 y ~15
# bloques → 6 y 4 bonus). El check solo FALLA con muchos bloques y 0 bonus
# (P(0 | 20) ≈ 0.3 %: señal real de regresión del drop). La evidencia del
# mecanismo son los tests de dominio (F3 fase 4) y las corridas con bonus.
P0=$(( 100 * (3 ** BLOCKS) / (4 ** BLOCKS) ))
if [ "$BONUS" -ge 1 ]; then
  ok "Check 4: bonus en la partida — $BONUS generado(s) de $BLOCKS bloque(s) roto(s) (drop 25 %), $BONPICK recogido(s)"
elif [ "$BLOCKS" -ge 20 ]; then
  bad "Check 4: $BLOCKS bloques rotos y 0 bonus — sospechoso (P(0)≈$P0 %): posible regresión del drop (RF-18)"
else
  warn "Check 4: 0 bonus con solo $BLOCKS bloque(s) roto(s) — comportamiento esperado (drop 25 %/bloque: P(0)=$P0 %). Evidencia del mecanismo: tests de dominio (F3 fase 4) + corridas 1 y 3 de este runbook (6 y 4 bonus)."
fi

ALERT=$(ev_count GUARD_ALERTED)
LOST=$(ev_count GUARD_LOST_TARGET)
DAMD=$(ev_count HERO_DAMAGED)
if [ "$ALERT" -ge 1 ]; then
  ok "Check 4b: IA de guardias viva — $ALERT alerta(s), $LOST pérdida(s) de objetivo, $DAMD daño(s) en héroes"
else
  bad "Check 4b: ningún guardia alertó a ningún héroe en toda la partida (EV GUARD_ALERTED=0)"
fi

IDS=$(me_ids A)
IDS_N=$(echo $IDS | tr ' ' '\n' | sort -u | tr '\n' ' ')
N=$(echo $IDS | wc -w)
WIN=$(me_winner A)
MISS=""
for id in $A_ID $B_ID; do
  echo " $IDS " | grep -q " $id " || MISS="$MISS $id"
done
if [ "$N" = "3" ] && [ -z "$MISS" ]; then
  ok "Check 5a: MatchEnd con 3 ids, incluye A y B (Ana es el 3.º): [$IDS_N]"
else
  bad "Check 5a: MatchEnd raro (ids=[$IDS_N], faltan:$MISS)"
fi
if [ "$WIN" != "-1" ] && [ -n "$WIN" ]; then
  ok "Check 5b: hay ganador (winnerId=$WIN)"
else
  warn "Check 5b: partida sin ganador (NO_WINNER) — la pantalla sigue debe dibujarse (check 6)"
fi
grep -q "sala $CODE1: partida terminó" "$WORK/server.log" \
  && ok "Check 5c: el servidor reportó el fin de la partida" \
  || bad "Check 5c: falta «partida terminó» en el log"

# ======================================================================
# 6. Pantalla de ganador de Ana (GAME_OVER)
# ======================================================================
say "Captura de la pantalla de ganador de Ana"
sleep 1.5
shot "fin-ganador.png"
# Título «¡GANÓ X!» (GLOW) centrado arriba: font.draw en y=h-60 → franja
# ~52-84 desde el arriba de la ventana; el mundo bajo el overlay 0.75 no
# casa con GLOW a tol 30 (se mezcla a ~25 % de brillo). Umbral calibrado
# contra la captura real de esta corrida: «¡GANÓ A!» (8 chars, el ganador
# fue el bot A) mide 91 px GLOW en la franja y el resto de la imagen no
# tiene GLOW fuera de la franja de revancha (545 px totales = 91 + 454).
# >60 deja paso a títulos cortos («¡GANÓ A!», «¡EMPATE!»); el resto de la
# imagen no aporta GLOW a la franja (los otros 454 px están en la franja
# de revancha, fila 404+).
glowtitle=$(cnt "fin-ganador.png" "$GLOW" 30 260 52 540 84)
ocrtitle=$(OCR_SCALE=4 OCR_LANG=eng OCR_PSM=7 python3 "$OCRP" "$CAP/fin-ganador.png" \
    0 36 260 52 540 84 2>/dev/null)
# Tabla de stats (WHITE): «Jugador Bajas Cristales» + 3 filas, ~104-190.
whitestats=$(cnt "fin-ganador.png" "$WHITE" 25 36 104 420 190)
# Franja de revancha (abajo): misma región y umbral que el check 11 de
# fase 7 (probados en vivo).
ocrfin=$(ocr "fin-ganador.png" 30 404 500 424)
glowfin=$(cnt "fin-ganador.png" "$GLOW" 30 30 404 500 424)
if [ "$glowtitle" -gt 60 ]; then
  ok "Check 6a: título del ganador visible en GLOW ($glowtitle px, OCR: [$ocrtitle])"
else
  bad "Check 6a: el título del ganador no se ve (GLOW=$glowtitle px, esperaba >60)"
fi
case "$(echo "$ocrtitle" | tr 'A-Z' 'a-z')" in
  *gano*|*ganó*|*empate*) ok "Check 6b: el OCR lee el título ([$ocrtitle])" ;;
  *) warn "Check 6b: el OCR no leyó el título (leyó: [$ocrtitle]); la puerta real es el GLOW de 6a" ;;
esac
if [ "$whitestats" -gt 300 ]; then
  ok "Check 6c: tabla de stats visible en WHITE ($whitestats px)"
else
  bad "Check 6c: la tabla de stats no se ve (WHITE=$whitestats px, esperaba >300)"
fi
case "$(echo "$ocrfin" | tr 'A-Z' 'a-z')" in
  *revanch*)
    ok "Check 6d: OCR lee «revancha» en la pantalla de fin ([$ocrfin], GLOW=$glowfin px)" ;;
  *)
    bad "Check 6d: el OCR no leyó «revancha» (leyó: [$ocrfin], GLOW=$glowfin px)" ;;
esac

# ======================================================================
# 7. Escaneo visual de las capturas — MEJOR ESFUERZO
# ======================================================================
say "Escaneando las $NCAP capturas en busca de guardias y bonus (fuera del HUD)"
BEST_GUARD=0; BEST_BONUS=0; BEST_COLOR=""; BESTCAP=""; BESTCAPB=""
for i in $(seq 1 "$NCAP"); do
  p="partida-$i.png"
  [ -f "$CAP/$p" ] || continue
  # GUARD en dos rectángulos: se excluye (0-200, 56-110), donde el HUD
  # escribe «Respawn en N s» en GUARD cuando Ana está muerta (contaminaría).
  n=$(cnt "$p" "$GUARD" 30 0 110 768 448)
  n=$((n + $(cnt "$p" "$GUARD" 30 200 56 768 110)))
  [ "$n" -gt "$BEST_GUARD" ] && { BEST_GUARD=$n; BESTCAP=$p; }
  # El CAMUFLAGE (#9fb8cc, gris azulado) queda EXCLUIDO del escaneo: a
  # tol 30 casa con los neutros de la niebla (medido en partida-12.png de
  # esta corrida: 443 px falsos positivos en un bbox de 364x357 px, con
  # píxeles reales como #b2bcc4 — borde de niebla/antialiasing, no un
  # sprite). Los tres colores vivos (verde/amarillo/rosa) no colisionan
  # (0 px de falsos positivos en las 12 capturas).
  for c in "$BONUS_HEALTH" "$BONUS_BOOSTER" "$BONUS_SUPERCHARGER"; do
    nb=$(cnt "$p" "$c" 30 0 56 768 448)
    if [ "$nb" -gt "$BEST_BONUS" ]; then BEST_BONUS=$nb; BEST_COLOR=$c; BESTCAPB=$p; fi
  done
done
if [ "$BEST_GUARD" -gt 150 ]; then
  ok "Check 7a: guardias VISTOS en pantalla ($BEST_GUARD px GUARD en $BESTCAP)"
else
  warn "Check 7a: SIN VERIFICAR visual de guardias (máx $BEST_GUARD px GUARD en $NCAP capturas; la niebla solo deja ver ~6 casillas alrededor de Ana). Evidencia sólida: check 2 (HB guards≥2), check 4b (GUARD_ALERTED/GUARD_LOST_TARGET en vivo) y tests de dominio."
fi
if [ "$BEST_BONUS" -gt 100 ]; then
  ok "Check 7b: bonus VISTO en pantalla ($BEST_BONUS px #$BEST_COLOR en $BESTCAPB)"
else
  warn "Check 7b: SIN VERIFICAR visual de bonus (máx $BEST_BONUS px en $NCAP capturas; el CAMUFLAGE queda excluido del escaneo, ver comentario). Evidencia sólida: check 4 (EV BONUS_SPAWNED≥1) + tests de dominio."
fi

say "Recorrido terminado. Capturas en $CAP"
[ "$FAIL" = "0" ] && ok "DoD de F3 verificado en vivo" || bad "hay checks fallidos"
exit "$FAIL"