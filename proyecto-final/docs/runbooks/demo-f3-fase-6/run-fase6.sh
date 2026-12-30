#!/usr/bin/env bash
# Recorrido vivo del DoD de F3 fase 6 (PROMPT-F3 §Fase 6, 3.8):
# «Verificación en vivo Xvfb (pixel scan/OCR): el HUD se ve, la cuenta se
# ve, la niebla oscurece».
#
# Escenario: modo ONLINE con 3 jugadores en la sala única (igual que el
# runbook de fase 5, reutilizado tal cual):
#   Ana  — cliente gráfico (Xvfb :95, ventana 768x448 en x=0, y=36),
#          espectadora ociosa: no recolecta nada, solo observa el HUD.
#   Bot1/Bot2 — BotFase5 headless (reutilizado de demo-f3-fase-5: mismo
#          protocolo que el cliente, tolera eventos desconocidos como el
#          SUDDEN_DEATH nuevo): recogen cristales del Núcleo y depositan
#          hasta CRYSTALS_TO_WIN=10 y disparan la cuenta final.
#
# Cadena de verificación:
#   0. La partida empieza con 3 jugadores (log del servidor): RF-21 sobre
#      sockets reales, no solo en tests.
#   1. Niebla de guerra (decisión 10 de PROMPT-F3): rejilla 8×5 sobre la
#      región de mundo x 0..768, y 48..338 (excluye banner y HUD, que son
#      espacio de pantalla y no se oscurecen). Celdas cercanas al héroe
#      claras (max ≥ 35) y lejanas oscuras (min ≤ 22), ratio ≥ 2.0.
#      Calibrado SIN niebla sobre la captura de fase 5 (00-partida.png):
#      82.7/50.7/1.63 → falla en min y en ratio: el check discrimina.
#   2. HUD (3.8): nombre «Ana (Tirador)» en CRYSTAL (>20 px; medido 44 en
#      la captura de fase 5), barra de cooldown LLENA en CRYSTAL (>500 px;
#      medido 1264 en el smoke de solo; en fase 5 la franja medía 0: la
#      barra es nueva de esta fase) y «K listo» en WHITE (>20 px en las
#      filas 40..54; medido 57, 0 en fase 5). El OCR de «K listo» es
#      check (lee «K listo» exacto sobre fondo de muro); el del nombre es
#      AVISO: la fuente es fina y tesseract lee «Awe»/«Ane» por «Ana».
#   3. Basamento: antes de la cuenta no hay GLOW en la franja del banner
#      (centro-arriba de la ventana de Ana; mismo check que fase 5).
#   4. Cuenta final (RF-22): al depositar 10 el servidor emite
#      COUNTDOWN_STARTED y Ana muestra el banner (GLOW > 200 px).
#
# Lo que NO se verifica aquí (queda documentado en
# docs/runbooks/checkpoint-F3-fase-6.md):
#   - Banner de muerte súbita: exige empate en el límite de
#     MATCH_SECONDS=480 (los bots ganan en 2-4 min; cambiar la duración
#     del match es balance y en F3 no se toca — decisión 7).
#   - Signos «!»/«?» de guardia en vivo: dependen de cazar un guardia en
#     CHASE/SEARCH sobre cámara (inestable); cubiertos por OnlineViewTest
#     (symbolFor) y por el estado que ya viaja en el snapshot.
#   - Indicadores de efectos (Propulsor/Supercargador/camuflaje): los bots
#     no rompen bloques destructibles de forma confiable; cubiertos por
#     HeroEffectsTest y SnapshotBufferTest (los ticks viajan).
#   - Reinicio de banners/cooldown en revancha (fix a80387d): exige una
#     partida completa + revancha rápida; cubierto por el camino normal
#     y por revisión de código.
#
# Pré-requisito: `mvn -q package` (server.jar y client.jar) antes de
# correrlo. Uso: bash docs/runbooks/demo-f3-fase-6/run-fase6.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
F2="$HERE/../demo-f2-fase-5"
F35="$HERE/../demo-f3-fase-5"
WORK="${FASE6_WORK:-$HOME/.local/share/crystalheist/f3-fase-6}"
CAP="$HERE/capturas"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
XD="$F2/xd.py"
OCRP="$F2/ocr_region.py"
SCAN="$HERE/scan_fase6.py"
BOT="$F35/BotFase5.java"
PORT=5555
export DISPLAY=:95
mkdir -p "$WORK" "$CAP"
FAIL=0
trap stop_all EXIT

# Colores (GameView.Palette): GLOW del banner, WHITE de «K listo» y las
# stats, CRYSTAL del nombre del Tirador y de la barra de cooldown llena
# (Ana es SHOOTER por defecto: el runbook no elige clase).
GLOW=a8f3ff
WHITE=e8f4ff
CRYSTAL=46e0ff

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
shot() { import -window root "$CAP/$1"; }
# cnt <png> <hex> <tol> <x0> <y0> <x1> <y1> — coords relativas a la ventana.
cnt() { python3 "$SCAN" count "$CAP/$1" 0 36 "$2" "$3" "$4" "$5" "$6" "$7"; }
# grid <png> <x0> <y0> <x1> <y1> <cols> <rows> — imprime «max min ratio».
grid() { python3 "$SCAN" grid "$CAP/$1" 0 36 "$2" "$3" "$4" "$5" "$6" "$7"; }
ocr() { python3 "$OCRP" "$CAP/$1" 0 36 "$2" "$3" "$4" "$5" 2>/dev/null; }

# wait_grep <regex> <timeout_s> <descripción>: espera una marca en los logs
# de los bots; si un bot sale antes de tiempo (TIMEOUT_BOT/READER_END/
# SIN_MATCHEND) o el servidor reporta un fallo interno (SEVERE), falla sin
# gastar el timeout completo (misma protección que el runbook de fase 5).
wait_grep() {
  local re="$1" t="$2" desc="$3"
  local end=$((SECONDS + t)) i=0
  while [ "$SECONDS" -lt "$end" ]; do
    if grep -qE "$re" "$WORK"/bot*.log 2>/dev/null; then return 0; fi
    if grep -qE "TIMEOUT_BOT|READER_END|SIN_MATCHEND" "$WORK"/bot*.log 2>/dev/null; then
      bad "$desc: un bot salió antes: $(grep -hE 'TIMEOUT_BOT|READER_END|SIN_MATCHEND' "$WORK"/bot*.log | head -1)"
      return 1
    fi
    if grep -q "SEVERE" "$WORK/server.log" 2>/dev/null; then
      bad "$desc: el servidor cayó: $(grep -A1 'SEVERE' "$WORK/server.log" | head -2 | tr '\n' ' ')"
      return 1
    fi
    i=$((i + 1))
    if [ $((i % 15)) -eq 0 ]; then
      say "  … esperando $desc (último latido: $(grep -h '^HB' "$WORK"/bot*.log 2>/dev/null | tail -1))"
    fi
    sleep 2
  done
  bad "$desc: timeout tras ${t}s"
  return 1
}

# ======================================================================
# 0. Jars, sonda y servidor
# ======================================================================
say "Preparando jars y compilando la sonda BotFase5 (reutilizada de fase 5)"
[ -f "$PROJ/server/target/server.jar" ] && [ -f "$PROJ/client/target/client.jar" ] \
  || { bad "faltan jars: corre mvn -q package antes"; exit 1; }
[ -d "$PROJ/core/target/classes" ] || { bad "core/target/classes no existe: corre mvn verify"; exit 1; }
[ -f "$BOT" ] || { bad "no está la sonda: $BOT"; exit 1; }
"$JAVAC" -cp "$PROJ/core/target/classes" -d "$WORK" "$BOT" \
  || { bad "compila BotFase5"; exit 1; }

start_xvfb

"$J" -jar "$PROJ/server/target/server.jar" --port "$PORT" \
    >"$WORK/server.log" 2>&1 </dev/null &
echo "$!" > "$WORK/server.log.pid"
for _ in $(seq 1 40); do
  grep -q "Listo para conexiones" "$WORK/server.log" 2>/dev/null && break
  sleep 0.25
done
grep -q "Listo para conexiones" "$WORK/server.log" 2>/dev/null \
  && ok "servidor listo en :$PORT (clave vacía, como el default del cliente)" \
  || { bad "el servidor no arrancó: $(tail -3 "$WORK/server.log")"; exit 1; }

# ======================================================================
# 1. Ana: espectadora lista en el lobby
# ======================================================================
say "Ana: cliente online en Xvfb (espectadora; R = listo)"
A=$(launch_client "client-Ana.log" --mode online --host localhost --port "$PORT" --name Ana) || exit 1
place "$A" 0
sleep 2.5
# R marca lista a Ana. La cuenta no arranca hasta que las 3 plazas estén
# listas, así que pulsarla antes que los bots es seguro (y el toggle no
# se pisa: nadie más la des-lista).
press "$A" r

# ======================================================================
# 2. Bots: entran, eligen clase y se listan
# ======================================================================
say "Bots: Bot1 y Bot2 (headless, SHOOTER, mismo protocolo que el cliente)"
"$J" -cp "$PROJ/core/target/classes:$WORK" BotFase5 localhost "$PORT" Bot1 \
    >"$WORK/bot1.log" 2>&1 </dev/null &
echo "$!" > "$WORK/bot1.log.pid"
"$J" -cp "$PROJ/core/target/classes:$WORK" BotFase5 localhost "$PORT" Bot2 \
    >"$WORK/bot2.log" 2>&1 </dev/null &
echo "$!" > "$WORK/bot2.log.pid"

wait_grep "MATCHSTART" 45 "la partida no empezó (¿Ana quedó lista?)" || exit 1
grep -q "partida empezó con 3 jugadores" "$WORK/server.log" \
  && ok "Check 0: la partida empezó con 3 jugadores sobre sockets reales" \
  || bad "Check 0: el servidor no reporta 3 jugadores: $(grep -E 'partida' "$WORK/server.log" | head -2)"
BOT1_ID=$(grep -oE "^ID=[0-9]+" "$WORK/bot1.log" | head -1 | cut -d= -f2)
BOT2_ID=$(grep -oE "^ID=[0-9]+" "$WORK/bot2.log" | head -1 | cut -d= -f2)
say "ids de los bots: Bot1=$BOT1_ID Bot2=$BOT2_ID"

# ======================================================================
# 3. Captura en partida: niebla, HUD y basamento del banner
# ======================================================================
say "Captura en partida (la carrera dura ~2-4 min; aquí solo se observa)"
sleep 3
shot "00-partida.png"

# --- Check 1: niebla de guerra (decisión 10) ---------------------------
# Rejilla 8×5 de celdas ~96×58 px sobre el mundo, excluyendo el banner
# (y 5..38) y el HUD (y 6..46 a la izquierda): ambos son espacio de
# pantalla y no se oscurecen. Sin niebla la rejilla es plana
# (fase 5: 82.7/50.7/1.63); con niebla las celdas a ≤6 casillas del
# héroe quedan a brillo completo y las de ≥10 casillas a ~20 %.
read -r gmax gmin gratio <<< "$(grid "00-partida.png" 0 48 768 338 8 5)"
awk -v mx="$gmax" -v mn="$gmin" -v r="$gratio" \
    'BEGIN{exit !(mx >= 35 && mn <= 22 && r >= 2.0)}' \
  && ok "Check 1: la niebla oscurece las casillas lejanas (max=$gmax min=$gmin ratio=$gratio)" \
  || bad "Check 1: niebla no visible o insuficiente (max=$gmax min=$gmin ratio=$gratio; esperaba max≥35, min≤22, ratio≥2.0)"

# --- Check 2: el HUD se ve (3.8) ----------------------------------------
# 2a. Nombre «Ana (Tirador)» en CRYSTAL (SHOOTER = #46e0ff). Región
# calibrada contra la captura de fase 5: el texto ocupa las filas 14-20 y
# las columnas 11-89 (44 px a tol 30); el mundo detrás es muro/suelo, que
# no casan con CRYSTAL.
n=$(cnt "00-partida.png" "$CRYSTAL" 30 4 6 150 28)
[ "$n" -gt 20 ] \
  && ok "Check 2a: nombre «Ana (Tirador)» en CRYSTAL ($n px)" \
  || bad "Check 2a: el nombre no se ve en el HUD (CRYSTAL=$n px, esperaba >20)"
# 2b. Barra de cooldown LLENA al inicio (ninguna pulsación: remaining=0 →
# relleno completo en el color de clase). En fase 5 la franja medía 0 px:
# la barra es nueva de esta fase, así que el check solo puede pasar si
# existe. Un cristal suelto en la franja aportaría ≤100 px; 500 es seguro.
n=$(cnt "00-partida.png" "$CRYSTAL" 20 9 34 167 42)
[ "$n" -gt 500 ] \
  && ok "Check 2b: barra de cooldown llena en CRYSTAL ($n px)" \
  || bad "Check 2b: la barra de cooldown no se ve (CRYSTAL=$n px, esperaba >500)"
# 2c. «K listo» en WHITE junto a la barra (x 176..~213, filas 42..52: la
# fuente se dibuja con el borde superior de la línea en hudY-26, así que
# el texto vive por debajo de la fila de la barra — medido en el smoke de
# solo, que usa el mismo layout). Región holgada: 57 px medidos.
n=$(cnt "00-partida.png" "$WHITE" 25 172 40 248 54)
[ "$n" -gt 20 ] \
  && ok "Check 2c: «K listo» en WHITE ($n px)" \
  || bad "Check 2c: «K listo» no se ve junto a la barra (WHITE=$n px, esperaba >20)"
# 2d. OCR: el de «K listo» es check (lee «K listo» exacto sobre el fondo,
# medido en el smoke de solo); el del nombre es AVISO — la fuente es fina
# y tesseract lee «Awe»/«Ane» por «Ana» (42 px de texto, poco fiable).
ocrk=$(ocr "00-partida.png" 172 40 248 54)
ocrname=$(ocr "00-partida.png" 4 6 150 28)
case "$(echo "$ocrk" | tr 'A-Z' 'a-z')" in
  *listo*) ok "Check 2d: OCR lee «$ocrk» junto a la barra" ;;
  *) bad "Check 2d: el OCR no leyó «K listo» (leyó: [$ocrk])" ;;
esac
case "$(echo "$ocrname" | tr 'A-Z' 'a-z')" in
  *an*|*aw*|*am*)
    ok "Check 2e: OCR suave reconoce el nombre: [$ocrname]" ;;
  *)
    warn "Check 2e: el OCR suave no pareció leer «Ana» (leyó: [$ocrname]); los conteos de píxel (2a-2c) son la puerta real" ;;
esac

# --- Check 3: basamento — sin banner antes de la cuenta -----------------
n=$(cnt "00-partida.png" "$GLOW" 30 150 5 620 38)
[ "$n" -lt 60 ] \
  && ok "Check 3: sin banner antes de la cuenta (GLOW=$n px)" \
  || bad "Check 3: hay GLOW en la franja del banner antes de la cuenta ($n px)"

# ======================================================================
# 4. Cuenta final → banner en Ana (RF-22)
# ======================================================================
say "Esperando COUNTDOWN (el primero en depositar 10 la declara)…"
wait_grep "COUNTDOWN leader=" 400 "nadie llegó a 10 cristales" || exit 1
LEADER_LINE=$(grep -hE "COUNTDOWN leader=" "$WORK"/bot*.log | head -1)
ok "Check 4a: cuenta final declarada por el servidor: $LEADER_LINE"
# El banner dura FINAL_COUNTDOWN_SECONDS=10 s; con 1 s de margen el
# restante aún se muestra cuando se dispara la captura.
sleep 1
shot "01-banner.png"
n=$(cnt "01-banner.png" "$GLOW" 30 150 5 620 38)
[ "$n" -gt 200 ] \
  && ok "Check 4b: banner «¡NOMBRE debe conservar!» visible en Ana (GLOW=$n px) — RF-22" \
  || bad "Check 4b: el banner no se ve en Ana (GLOW=$n px, esperaba >200)"

say "Recorrido terminado. Capturas en $CAP"
[ "$FAIL" = "0" ] && ok "DoD fase 6 verificado en vivo" || bad "hay checks fallidos"
exit "$FAIL"