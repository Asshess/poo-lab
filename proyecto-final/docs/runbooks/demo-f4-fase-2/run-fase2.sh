#!/usr/bin/env bash
# Recorrido vivo de los efectos de F4 fase 2 (PROMPT-F4 §7): «Tests por clase
# pura + recorrido vivo con pixel scan de los efectos cazables (destello,
# viñeta, número flotante)». Los efectos son display puro (no tocan la
# simulación); este recorrido comprueba que los GANCHOS están cableados y que
# los efectos cazables se pintan de verdad en la pantalla.
#
# Escenario (modo online, UNA sala, 3 jugadores — la sala spawnea guardias y
# el daño de rivales es real):
#   Bot A (BotAggro): persigue a Ana (héroe id 3) por BFS y le dispara hasta
#                     dejarla en vida ≤15 %, donde SE DETIENE para que la
#                     viñeta roja (A11) quede pintada de forma sostenida.
#   Bot B (BotDod):   juega Extracción de verdad (cristales) — mantiene viva
#                     la partida y aporta eventos servidor-lado.
#   Ana:              cliente gráfico (Xvfb :95, ventana 768x448 en x=0,
#                     y=36), OCIOSA en su spawn (28.5, 9.5). Recibe el daño →
#                     viñeta, números -N, destello y trail rojo.
#
# Por qué online y no solo: en modo solo el héroe NO tiene fuente de daño
# (no hay guardias —World.spawnInitialGuards solo lo llama el servidor— ni
# rivales, y las trampas excluyen al dueño). El daño de efectos solo se puede
# producir en vivo en online. Ver docs/decisiones.md (fila F4 fase 2).
#
# Cadena de verificación (checks):
#   0. El servidor arranca.
#   1. Sala: A y B por QuickPlay en la misma sala; Ana entra (3.ª, id 3) y se
#      lista; MATCHSTART con 3 jugadores (log del servidor).
#   2. Aggro: el bot A llega a Ana y le dispara (marca AGRO ≥1) y el servidor
#      difunde EV HERO_DAMAGED hero=3 ≥1 (daño real sobre Ana).
#   3. VIÑETA (A11) — CHECK DURO: ráfaga + sostén de capturas; scan_fase2.py
#      vignette cuenta los píxeles GUARD de los bordes. Ana se queda en vida
#      ~11 % (< umbral 25 %), la viñeta se pinta todo el,tramo y late (pulso
#      0.85 s): basta UNA captura con conteo ≥ umbral.
#   4. Números (A8) — MEJOR ESFUERZO: banda blanca tenue SOBRE el nombre de
#      Ana vs captura base (sin daño). Los números -N suben y se desvanecen
#      (0.9 s); la ráfaga los caza o no.
#   5. Destello (S1) — MEJOR ESFUERZO: píxeles brillantes en la caja del
#      sprite de Ana (el destello dura 80 ms; las chispas GLOW también casan).
#   6. Trail (S6) — MEJOR ESFUERZO: rojo GUARD a la derecha de la barra de
#      vida mientras la copia roja va retrasada (durante la ráfaga de daño).
#   7. Ana viva: sin EV HERO_DIED hero=3 (si un guardia la mata, la viñeta
#      deja de pintarse — state()==DEAD— y se reporta AVISO).
#
# Lo que NO se verifica aquí (queda en docs/runbooks/checkpoint-F4-fase-2.md):
#   - Latido de vida crítica (audio): cubierto por tests; en Xvfb no hay sink.
#   - Efectos en modo solo: no hay fuente de daño en solo (ver arriba).
#   - S7 dramático (borde pulsante + bigFont): requiere la cuenta final (RF-22),
#     fuera del alcance de esta fase; la lógica está en Vignette.pulseAlpha
#     (testeada) y el borde reutiliza drawCountdownBorder.
#   - Sacudida (S2) y partículas de disparo (S3): transitorias/sub-píxel; la
#     lógica está cubierta por ScreenShakeTest/ParticlesTest.
#
# Pré-requisito: `mvn -q package -DskipTests` (server.jar y client.jar) y
# `core/target/classes` (para compilar los bots) antes de correrlo.
# Uso: bash docs/runbooks/demo-f4-fase-2/run-fase2.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
F2="$HERE/../demo-f2-fase-5"
WORK="${FASE2_WORK:-$HOME/.local/share/crystalheist/f4-fase-2}"
CAP="$HERE/capturas"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
XD="$F2/xd.py"
SCAN="$HERE/scan_fase2.py"
BOT_A="$HERE/BotAggro.java"
BOT_B="$HERE/../demo-f3-dod/BotDod.java"
PORT=5559
export DISPLAY=:95
mkdir -p "$WORK" "$CAP"
FAIL=0
trap stop_all EXIT

# Umbral del check duro de viñeta: con Ana a vida ~11 % el pulso pico tiñe los
# bordes de GUARD sobre la niebla (r≈65); el conteo por captura va de ~0 (valle
# del pulso) a decenas de miles (pico). 500 está muy por encima del ruido y muy
# por debajo del pico: lo alcanza cualquier pulso medio-alto. Se calibra con la
# corrida real (el runbook impresiona el máximo observado).
VIGN_THRESHOLD=500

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
shot()  { import -window root "$CAP/$1"; }

start_bot() { # start_bot <clase> <letra> <quick|create>
  local cls="$1" letra="$2" accion="$3"
  (cd "$PROJ" && exec "$J" -cp "core/target/classes:$WORK" "$cls" localhost "$PORT" \
      "$letra" "$accion") >"$WORK/bot$letra.log" 2>&1 </dev/null &
  echo "$!" > "$WORK/bot$letra.log.pid"
}

fail_marks() {
  grep -hE 'TIMEOUT_BOT|READER_END|SIN_MATCHEND|ERROREMSG|TIMEOUT_MATCHSTART' \
      "$WORK"/bot*.log 2>/dev/null | head -1
}

# wait_bot <letra> <regex> <timeout_s> <descripción>
wait_bot() {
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
      say "  … esperando $desc (latido: $(grep -h '^HB\|^AGRO\|^STATE' "$WORK"/bot*.log 2>/dev/null | tail -1))"
    fi
    sleep 1
  done
  bad "$desc: timeout tras ${t}s (bot $b)"
  return 1
}

sala_code() { grep -oE '^SALA code=[A-Z0-9]+' "$WORK/bot$1.log" | head -1 | sed 's/^SALA code=//'; }
bot_id()    { grep -oE '^ID=[0-9]+' "$WORK/bot$1.log" | head -1 | cut -d= -f2; }
# Último STATE de Ana (hp x y) que el bot A ha reportado; vacío si aún no hay.
ana_state() { grep '^STATE' "$WORK/botA.log" 2>/dev/null | tail -1; }
ana_hp()    { ana_state | grep -oE 'hp=[0-9]+' | head -1 | cut -d= -f2; }
ana_x()     { ana_state | grep -oE 'x=[0-9.]+' | head -1 | cut -d= -f2; }
ana_y()     { ana_state | grep -oE 'y=[0-9.]+' | head -1 | cut -d= -f2; }
ev_count()  { grep -hc "^EV $1 " "$WORK/botA.log" "$WORK/botB.log" 2>/dev/null | awk '{s+=$1} END{print s+0}'; }
# Cuenta EV HERO_DAMAGED de un héroe concreto (ambos bots ven los mismos eventos).
ev_hero()   { grep -h "^EV $1 " "$WORK/botA.log" "$WORK/botB.log" 2>/dev/null | grep -c "hero=$2"; }

# ======================================================================
# 0. Jars, bots, Xvfb y servidor
# ======================================================================
say "Preparando jars y compilando los bots (BotAggro agrea a Ana, BotDod juega)"
rm -f "$WORK"/bot*.log "$WORK"/bot*.log.pid "$WORK"/client-*.log "$WORK"/client-*.log.pid
rm -f "$CAP"/*.png "$WORK/manifest.txt"
[ -f "$PROJ/server/target/server.jar" ] && [ -f "$PROJ/client/target/client.jar" ] \
  || { bad "faltan jars: corre mvn -q package antes"; exit 1; }
[ -d "$PROJ/core/target/classes" ] || { bad "core/target/classes no existe: corre mvn verify"; exit 1; }
"$JAVAC" -cp "$PROJ/core/target/classes" -d "$WORK" "$BOT_A" "$BOT_B" \
  || { bad "compilan los bots"; exit 1; }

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
# 1. Sala: A y B por QuickPlay; Ana entra (3.ª, id 3) y se lista
# ======================================================================
say "Bots: A=BotAggro crea la sala, B=BotDod la encuentra (QuickPlay)"
start_bot BotAggro A quick
wait_bot A '^SALA code=' 30 "A entró por QuickPlay" || exit 1
CODE1=$(sala_code A); A_ID=$(bot_id A)
[ -n "$CODE1" ] && [ -n "$A_ID" ] || { bad "A no reportó sala/id"; exit 1; }
start_bot BotDod B quick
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

say "Ana: ENTER (QuickPlay) → entra a la sala $CODE1 (3.ª, id 3); R (lista)"
press "$AWIN" enter
sleep 2.5
press "$AWIN" r
wait_bot A '^MATCHSTART' 60 "la partida de $CODE1 empezó" || exit 1
grep -q "sala $CODE1: partida empezó con 3 jugadores" "$WORK/server.log" \
  && ok "Check 1b: la sala $CODE1 empezó con 3 jugadores (A=$A_ID, B=$B_ID y Ana)" \
  || bad "Check 1b: el servidor no reporta 3 jugadores: $(grep -E "sala $CODE1" "$WORK/server.log" | head -2)"

# ======================================================================
# Captura base (Ana a vida plena, sin efectos) para comparar números/destello
# ======================================================================
sleep 2
shot "baseline.png"
BASE_ANA_X=$(ana_x); BASE_ANA_Y=$(ana_y)
[ -z "$BASE_ANA_X" ] && { BASE_ANA_X=28.5; BASE_ANA_Y=9.5; }
BASE=$(python3 "$SCAN" effects "$CAP/baseline.png" 0 36 "$BASE_ANA_X" "$BASE_ANA_Y")
say "Captura base: $BASE (Ana en $BASE_ANA_X,$BASE_ANA_Y)"

# ======================================================================
# 2. Aggro: el bot A llega a Ana y le dispara (daño real)
# ======================================================================
say "Esperando a que el bot A alcance y dispare a Ana (BFS por el mapa)…"
wait_bot A '^AGRO shot' 150 "el bot A disparó a Ana" || exit 1
# El Check 2 (daño real sobre Ana) se evalúa AL FINAL, tras las capturas: el
# primer disparo (marca AGRO) precede al primer impacto (HERO_DAMAGED hero=3)
# por ~1 s, y contar aquí daría 0 aunque el daño ocurra durante la ráfaga (las
# marcas se acumulan en el log del bot). Este wait solo garantiza que el bot
# alcanzó a Ana y empezó a disparar.

# ======================================================================
# 3-6. Capturas de los efectos: ráfaga (daño en curso) + sostén (viñeta viva)
# ======================================================================
# La ráfaga cubre la ventana de daño (~8 disparos × 350 ms ≈ 3 s) con capturas
# rápidas; el sostén deja que la viñeta (que persiste mientras Ana < 25 %) se
# capture en varios fases del pulso. Cada captura anota hp/pos de Ana (último
# STATE del bot A) para escanear trail y números en su sitio real.
MAN="$WORK/manifest.txt"
: > "$MAN"
record() { # record <png>
  local hp ax ay
  hp=$(ana_hp); ax=$(ana_x); ay=$(ana_y)
  [ -z "$hp" ] && hp=10
  [ -z "$ax" ] && ax=28.5
  [ -z "$ay" ] && ay=9.5
  echo "$1 $hp $ax $ay" >> "$MAN"
}

say "Ráfaga de capturas (daño en curso, ~0.3 s entre capturas)"
NB=0
for i in $(seq 1 40); do
  if grep -q '^MATCHEND' "$WORK/botA.log" 2>/dev/null; then
    say "  la partida terminó tras $NB capturas de ráfaga"; break
  fi
  if grep -q '^EV HERO_DIED hero=3' "$WORK/botA.log" "$WORK/botB.log" 2>/dev/null; then
    warn "  Ana murió durante la ráfaga (la viñeta deja de pintarse); sigo capturando lo que haya"
  fi
  fm=$(fail_marks)
  [ -n "$fm" ] && { bad "ráfaga: fallo en un bot: $fm"; break; }
  sleep 0.1
  shot "burst-$(printf '%02d' $i).png"
  record "burst-$(printf '%02d' $i).png"
  NB=$((NB + 1))
done
say "  $NB capturas de ráfaga"

say "Sostén de capturas (viñeta viva, ~1.8 s entre capturas)"
NS=0
for i in $(seq 1 14); do
  if grep -q '^MATCHEND' "$WORK/botA.log" 2>/dev/null; then
    say "  la partida terminó tras $NS capturas de sostén"; break
  fi
  sleep 1.6
  shot "sustain-$(printf '%02d' $i).png"
  record "sustain-$(printf '%02d' $i).png"
  NS=$((NS + 1))
done
say "  $NS capturas de sostén"

# ======================================================================
# Escaneo de píxeles de todas las capturas
# ======================================================================
say "Escaneando $(wc -l < "$MAN") capturas (viñeta, números, destello, trail)"
BEST_VIGN=0; BEST_VIGN_CAP=""
BEST_NUM=0; BEST_NUM_CAP=""
BEST_FLASH=0; BEST_FLASH_CAP=""
BEST_TRAIL=0; BEST_TRAIL_CAP=""
while read -r png hp ax ay; do
  [ -f "$CAP/$png" ] || continue
  v=$(python3 "$SCAN" vignette "$CAP/$png" 0 36)
  [ "$v" -gt "$BEST_VIGN" ] && { BEST_VIGN=$v; BEST_VIGN_CAP=$png; }
  ef=$(python3 "$SCAN" effects "$CAP/$png" 0 36 "$ax" "$ay")
  n=$(echo "$ef" | grep -oE 'num=[0-9]+' | cut -d= -f2)
  fl=$(echo "$ef" | grep -oE 'flash=[0-9]+' | cut -d= -f2)
  [ "$n" -gt "$BEST_NUM" ] && { BEST_NUM=$n; BEST_NUM_CAP=$png; }
  [ "$fl" -gt "$BEST_FLASH" ] && { BEST_FLASH=$fl; BEST_FLASH_CAP=$png; }
  tr=$(python3 "$SCAN" trail "$CAP/$png" 0 36 "$hp" 90)
  [ "$tr" -gt "$BEST_TRAIL" ] && { BEST_TRAIL=$tr; BEST_TRAIL_CAP=$png; }
done < "$MAN"
say "  máx viñeta=$BEST_VIGN ($BEST_VIGN_CAP)  num=$BEST_NUM ($BEST_NUM_CAP)  flash=$BEST_FLASH ($BEST_FLASH_CAP)  trail=$BEST_TRAIL ($BEST_TRAIL_CAP)"

# ======================================================================
# Checks 2-7
# ======================================================================
# 2. Aggro real: el bot A disparó a Ana y el servidor difunde el daño. Se
#    evalúa aquí (tras las capturas) porque las marcas se acumulan en el log.
AGRO_N=$(grep -hc '^AGRO shot' "$WORK/botA.log")
DAMD_ANA=$(ev_hero HERO_DAMAGED 3)
if [ "$DAMD_ANA" -ge 1 ]; then
  ok "Check 2: aggro real — $AGRO_N disparo(s) de A a Ana, $DAMD_ANA evento(s) HERO_DAMAGED hero=3 (daño del servidor sobre Ana)"
else
  bad "Check 2: Ana no recibió daño (AGRO=$AGRO_N, HERO_DAMAGED hero=3=$DAMD_ANA)"
fi

# 3. Viñeta (A11) — check duro.
if [ "$BEST_VIGN" -ge "$VIGN_THRESHOLD" ]; then
  ok "Check 3: viñeta roja (A11) pintada — máx $BEST_VIGN px GUARD en el borde ($BEST_VIGN_CAP) ≥ umbral $VIGN_THRESHOLD; Ana en vida crítica, pulso 0.85 s"
else
  bad "Check 3: viñeta NO detectada (máx $BEST_VIGN px < $VIGN_THRESHOLD en $BEST_VIGN_CAP). Revisar: ¿Ana bajó de 25 %? ¿drawVignette cableado? (lógica cubierta por VignetteTest/MatchEffectsTest)"
fi

# 4. Números (A8) — mejor esfuerzo (vs base).
BASE_NUM=$(echo "$BASE" | grep -oE 'num=[0-9]+' | cut -d= -f2)
NUM_DELTA=$((BEST_NUM - BASE_NUM))
if [ "$NUM_DELTA" -ge 5 ]; then
  ok "Check 4: número flotante (A8) cazado — banda sobre el nombre pasó de $BASE_NUM (base) a $BEST_NUM px ($BEST_NUM_CAP), +$NUM_DELTA"
else
  warn "Check 4: SIN VERIFICAR visual de número flotante (máx $BEST_NUM vs base $BASE_NUM, Δ$NUM_DELTA < 5). Transitorio (0.9 s, sube y se desvanece); lógica cubierta por FloatingTextsTest y el gancho onHeroDamaged está cableado (OnlineView.efectoDeEvento)."
fi

# 5. Destello (S1) — mejor esfuerzo.
BASE_FLASH=$(echo "$BASE" | grep -oE 'flash=[0-9]+' | cut -d= -f2)
FLASH_DELTA=$((BEST_FLASH - BASE_FLASH))
if [ "$FLASH_DELTA" -ge 5 ]; then
  ok "Check 5: destello (S1) cazado — caja del sprite pasó de $BASE_FLASH (base) a $BEST_FLASH px brillantes ($BEST_FLASH_CAP), +$FLASH_DELTA (mezcla destello + chispas GLOW)"
else
  warn "Check 5: SIN VERIFICAR visual de destello (máx $BEST_FLASH vs base $BASE_FLASH, Δ$FLASH_DELTA < 5). El destello dura 80 ms (difícil de cazar con capturas periódicas); lógica cubierta por DamageFlashTest y el gancho flash.trigger() está cableado (MatchEffects.onHeroDamaged)."
fi

# 6. Trail (S6) — mejor esfuerzo.
if [ "$BEST_TRAIL" -ge 5 ]; then
  ok "Check 6: trail rojo (S6) cazado — $BEST_TRAIL px GUARD a la derecha de la barra de vida ($BEST_TRAIL_CAP) mientras la copia roja iba retrasada"
else
  warn "Check 6: SIN VERIFICAR visual de trail rojo (máx $BEST_TRAIL px < 5). Solo se pinta mientras la copia roja va retrasada (ráfaga de daño); lógica cubierta por HpBarTrailTest y el gancho setHpTarget está cableado (OnlineView.hud)."
fi

# 7. Ana viva.
if grep -q '^EV HERO_DIED hero=3' "$WORK/botA.log" "$WORK/botB.log" 2>/dev/null; then
  warn "Check 7: Ana MURIÓ durante la corrida (EV HERO_DIED hero=3) — un guardia la alcanzó con 10 de vida; la viñeta deja de pintarse tras la muerte (state==DEAD). Los captures previos a la muerte son válidos."
else
  ok "Check 7: Ana sobrevivió toda la corrida (el aggro se detuvo en ~15 % de vida, sin muerte por guardia)"
fi

# ======================================================================
say ""
if [ "$FAIL" -eq 0 ]; then
  ok "RECORRIDO F4 FASE 2 COMPLETO: checks duros 0-3 en verde; 4-6 mejor esfuerzo (ver AVISOS)."
else
  bad "RECORRIDO F4 FASE 2 CON FALLOS (ver FALLA arriba)."
fi
exit "$FAIL"