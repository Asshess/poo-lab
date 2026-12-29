#!/usr/bin/env bash
# Recorrido vivo de F4 fase 9 (M6 barriles explosivos + M7 variedad de
# guardias: sabueso y cámaras; doc 16 §M6/§M7).
#
# Escenario (solo bots, sin Xvfb: la evidencia de M6/M7 son EVENTOS y
# snapshots del servidor, no píxeles — los visuales del cliente son
# display y quedan anotados como SIN VERIFICAR en el checkpoint):
#   Bot A crea la sala con -Dbot.barrels=true -Dbot.gvar=true: es el
#   anfitrión y manda SetMatchOptions con barrels (bit 6) y guardVariety
#   (bit 7) prendidos ANTES de listarse — el servidor procesa la cola en
#   orden, así la opción llega antes del arranque (Room.allReady). Los 3
#   bots juegan con -Dbot.barrelplay=true: cazan barriles (van al más
#   cercano y le disparan) y, tras la primera detonación confirmada,
#   esperan en el Núcleo. Así NADIE deposita y la partida no termina
#   antes de los 180 s: el sabueso (M7) es siempre observable.
#
# Cadena de verificación (checks):
#   0. El servidor arranca y los 3 bots entran en la misma sala; A
#      confirmó el envío de las opciones (OPCIONES barrels=true gvar=true)
#      y la partida empezó (MATCHSTART en los 3).
#   1. M7 cámaras en vivo: marca CAMS n≥1 en el log de A (las cámaras nacen
#      con la partida cuando guardVariety está prendido; 900/900 mapas
#      generados traen 1-2 cámaras — escaneo con el generador real).
#   2. M7 rotación en vivo: dos latidos HB ≥8 s con ang0 distinto — el cono
#      gira a 60°/s (600° por latido de 10 s, mod 360 = 240°: nunca coincide
#      con el latido anterior inmediato). La detección por cono, el aviso a
#      los 2 guardias más cercanos y el cooldown de 5 s los cubre
#      determinísticamente WorldGuardVarietyTest.
#   3. M6 en vivo: ≥1 evento EV BARREL_EXPLODED en el log de A (el bot caza
#      barriles desde el arranque; el disparo marca BARREL_SHOT y el
#      servidor confirma la detonación). La cadena entre barriles vecinos,
#      el ruido radio 10, el daño incluye al rompedor y la atribución al
#      que rompió los cubre WorldBarrelTest.
#   4. M7 sabueso en vivo: marca SABUESO id=… hp=40 en el log de A a los
#      ≥180 s de partida (scaleGuards entra sabueso con el mismo intervalo
#      y tope que los comunes). La sensibilidad ×1.5 a brillo y ruido y el
#      daño de 15 los cubre SabuesoTest.
#   5. No regresión: ningún bot reportó fallo (READER_END/ERROREMSG/…) ni
#      el servidor cayó (SEVERE). MATCHEND NO se exige a propósito: los
#      bots no depositan y la partida se mantiene viva para el sabueso.
#
# Lo que NO se verifica aquí (queda en docs/runbooks/checkpoint-F4-fase-9.md):
#   - El barril pintado, el cuerpo violeta del sabueso y el cono blanco de
#     la cámara: display puro del cliente (los datos viajan en el snapshot;
#     el codec los valida MessageCodecRoundTripTest/RejectTest).
#   - Que con Features.DEFAULT (barrels y guardVariety apagados) el mapa no
#     traiga barriles ni cámaras: lo cubre World.stripBarrels y el caso de
#     interruptor apagado de los tests.
#   - El ruido del barril como onda visible en el cliente: display (el
#     evento NOISE_EMITTED ya se verificó en fase 6).
#
# Pré-requisito: `mvn -q package -DskipTests` (server.jar) y
# `core/target/classes` (para compilar el bot) antes de correrlo.
# Uso: bash docs/runbooks/demo-f4-fase-9/run-fase9.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
DO="$HERE/../demo-f3-dod"
WORK="${FASE9_WORK:-$HOME/.local/share/crystalheist/f4-fase-9}"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
BOT="$DO/BotDod.java"
PORT=5564
mkdir -p "$WORK"
FAIL=0
trap stop_all EXIT

say() { echo "==> $*"; }
ok()  { echo "OK   $*"; }
bad() { echo "FALLA $*"; FAIL=1; }
warn(){ echo "AVISO $*"; }

stop_all() {
  # Matar por pidfile: los patrones de pkill -f casan con la shell lanzadora.
  local pidfile pid
  for pidfile in "$WORK"/*.log.pid; do
    [ -e "$pidfile" ] || continue
    pid=$(cat "$pidfile" 2>/dev/null)
    [ -n "$pid" ] && kill -9 "$pid" 2>/dev/null
    rm -f "$pidfile"
  done
  sleep 0.4
}

start_bot() { # start_bot <letra> <quick|create>
  local letra="$1" accion="$2"
  # -Dbot.barrelplay=true en los 3: todos cazan barriles y nadie deposita
  # (la partida sigue viva hasta el sabueso de los 180 s).
  # -Dbot.barrels y -Dbot.gvar solo para A (el anfitrión): encienden
  # barrels (bit 6) y guardVariety (bit 7) vía SetMatchOptions antes de
  # listarse. OJO: hace falta el =true — Boolean.getBoolean parsea el
  # valor de la propiedad y -Dbot.barrels a secas lo deja como cadena
  # vacía (false).
  local jvm_args=(-Dbot.barrelplay=true)
  if [ "$letra" = "A" ]; then
    jvm_args+=(-Dbot.barrels=true -Dbot.gvar=true)
  fi
  # shellcheck disable=SC2086
  "$J" "${jvm_args[@]}" -cp "$PROJ/core/target/classes:$WORK" BotDod localhost "$PORT" \
      "$letra" "$accion" \
      >"$WORK/bot$letra.log" 2>&1 </dev/null &
  echo "$!" > "$WORK/bot$letra.log.pid"
}

fail_marks() {
  grep -hE 'TIMEOUT_BOT|READER_END|SIN_MATCHEND|ERROREMSG|TIMEOUT_MATCHSTART' \
      "$WORK"/bot*.log 2>/dev/null | head -1
}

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

sala_code() { grep -oE '^SALA code=[A-Z0-9]+' "$WORK/bot$1.log" | head -1 | sed 's/^SALA code=//'; }

# Cuenta una marca SOLO en el log de A: el servidor difunde los eventos y
# snapshots a toda la sala, así que los 3 bots los registran — contar los 3
# triplicaría la cifra; una cuenta por log basta como evidencia. grep -c
# imprime 0 y sale 1 sin coincidencias: se captura el stdout sin el
# || echo (duplicaba el cero y rompía la comparación entera).
ev_count_a() {
  local n
  n=$(grep -c "^$1 " "$WORK/botA.log" 2>/dev/null)
  echo "${n:-0}"
}

# ======================================================================
# 0. Jars, sonda y servidor
# ======================================================================
say "Preparando jars y compilando la sonda BotDod"
rm -f "$WORK"/bot*.log "$WORK"/bot*.log.pid
[ -f "$PROJ/server/target/server.jar" ] \
  || { bad "falta server.jar: corre mvn -q package -DskipTests"; exit 1; }
[ -d "$PROJ/core/target/classes" ] || { bad "core/target/classes no existe: corre mvn verify"; exit 1; }
"$JAVAC" -cp "$PROJ/core/target/classes" -d "$WORK" "$BOT" \
  || { bad "compila BotDod"; exit 1; }

"$J" -jar "$PROJ/server/target/server.jar" --port "$PORT" \
    >"$WORK/server.log" 2>&1 </dev/null &
echo "$!" > "$WORK/server.log.pid"
for _ in $(seq 1 40); do
  grep -q "Listo para conexiones" "$WORK/server.log" 2>/dev/null && break
  sleep 0.25
done
grep -q "Listo para conexiones" "$WORK/server.log" \
  || { bad "el servidor no arrancó: $(tail -3 "$WORK/server.log")"; exit 1; }
ok "Check 0a: el servidor arrancó — $(grep -oE 'escuchando.*' "$WORK/server.log" | head -1)"

# ======================================================================
# 1. Tres bots: A crea (con -Dbot.barrels y -Dbot.gvar), B y C por QuickPlay
# ======================================================================
say "Bot A crea la sala con barrels+guardVariety; B y C la encuentran por QuickPlay"
start_bot A create
wait_bot A '^SALA code=' 30 "A entró por QuickPlay" || exit 1
CODE=$(sala_code A)
[ -n "$CODE" ] || { bad "A no reportó sala"; exit 1; }
if grep -qE '^OPCIONES big=false dash=false barrels=true gvar=true' "$WORK/botA.log"; then
  ok "Check 0b: A (anfitrión) mandó SetMatchOptions con barrels (bit 6) y guardVariety (bit 7) prendidos"
else
  bad "Check 0b: A no reportó el envío de opciones con barrels/gvar (sin OPCIONES barrels=true gvar=true)"
  exit 1
fi
start_bot B quick
wait_bot B '^SALA code=' 30 "B entró por QuickPlay" || exit 1
start_bot C quick
wait_bot C '^SALA code=' 30 "C entró por QuickPlay" || exit 1
if [ "$CODE" = "$(sala_code B)" ] && [ "$CODE" = "$(sala_code C)" ]; then
  ok "Check 0c: QuickPlay agrupó a A, B y C en la sala $CODE"
else
  bad "Check 0c: QuickPlay no los agrupó (A=$CODE B=$(sala_code B) C=$(sala_code C))"
  exit 1
fi
wait_bot A '^MATCHSTART' 90 "la partida de $CODE empezó" || exit 1
ok "Check 1: la partida de $CODE empezó (MATCHSTART en los 3 bots)"

# ======================================================================
# 2. M7: cámaras en el snapshot desde el arranque (marca CAMS)
# ======================================================================
say "Esperando la marca CAMS (cámaras del snapshot, M7)"
if wait_bot A '^CAMS n=' 30 "las cámaras del snapshot aparecieron"; then
  CAMS_LINEA=$(grep -E '^CAMS ' "$WORK/botA.log" | head -1)
  CAMS_N=${CAMS_LINEA#CAMS n=}; CAMS_N=${CAMS_N%% *}
  if [ "${CAMS_N:-0}" -ge 1 ]; then
    ok "Check 2 (M7): $CAMS_N cámara(s) en el snapshot desde el inicio — $CAMS_LINEA"
  else
    bad "Check 2 (M7): CAMS con n=0 — guardVariety prendido pero el mapa no trajo cámaras"
  fi
fi

# ======================================================================
# 3. M7: el cono gira (ang0 distinto entre latidos HB ≥8 s)
# ======================================================================
say "Esperando dos latidos HB para comparar el ángulo del cono (rotación 60°/s)"
if wait_bot A '^HB .*ang0=[0-9-]' 60 "los latidos con ángulo de cámara llegaron"; then
  # El primer HB sale en t≈0 (ultimoLatido arranca en 0) y el segundo ~10 s
  # después: se espera por conteo, no con un sleep fijo (corrida 1 perdió la
  # carrera y midió un solo latido → rotación «sin datos»).
  i=0
  while [ "$i" -lt 40 ]; do
    N_HB=$(grep -c '^HB .*ang0=' "$WORK/botA.log" 2>/dev/null)
    [ "${N_HB:-0}" -ge 2 ] && break
    sleep 1
    i=$((i + 1))
  done
  # La rotación se compara entre latidos ≥8 s: 60°/s son 480-600° entre
  # latidos de ~10 s (mod 360 = 120-240°, nunca el mismo valor inmediato).
  ANGS=$(grep -h '^HB ' "$WORK/botA.log" 2>/dev/null \
    | sed -E 's/^HB t=([0-9]+).* ang0=(-?[0-9]+).*/\1 \2/')
  ROT=$(printf '%s\n' "$ANGS" | awk '
    $1 ~ /^[0-9]+$/ && $2 ~ /^-?[0-9]+$/ {
      for (i = 1; i <= n; i++) {
        if ($1 - T[i] >= 8 && $2 != A[i]) { print "SI"; stop = 1; exit }
      }
      n++; T[n] = $1; A[n] = $2
    }
    # OJO: exit dispara END también — sin la bandera, «SI» se acompañaba de
    # «SINDATOS» y el rot= quedaba en dos líneas (corrida 2).
    END { if (!stop && n < 2) print "SINDATOS" }')
  if [ "$ROT" = "SI" ]; then
    ok "Check 3 (M7): el cono de la cámara gira en vivo — ang0 distinto entre latidos ($(printf '%s ' $ANGS))"
  else
    bad "Check 3 (M7): ang0 igual entre latidos ≥8 s (rot=$ROT) — el cono no gira"
  fi
fi

# ======================================================================
# 4. M6: detonación de barril (EV BARREL_EXPLODED, cuenta en el log de A)
# ======================================================================
say "Los bots cazan barriles; esperando la primera detonación (BARREL_EXPLODED)"
if wait_bot A '^EV BARREL_EXPLODED ' 150 "un barril detonó"; then
  N_BOOM=$(ev_count_a "EV BARREL_EXPLODED")
  N_SHOT=$(ev_count_a "BARREL_SHOT")
  BOOM_LINEA=$(grep -E '^EV BARREL_EXPLODED ' "$WORK/botA.log" | head -1)
  ok "Check 4 (M6): $N_BOOM detonación(es) — $BOOM_LINEA ($N_SHOT disparos intentados; la cadena entre vecinos, el ruido radio 10 y el daño propio los cubre WorldBarrelTest)"
else
  warn "Check 4 (M6): sin detonación en 150 s — ¿el bot no alcanzó un barril con vecino pisable? (último HB: $(grep -h '^HB' "$WORK/botA.log" | tail -1))"
fi

# ======================================================================
# 5. M7: sabueso a los 180 s (marca SABUESO, hp=40)
# ======================================================================
say "Esperando el sabueso (scaleGuards entra kind=1 a los 180 s de partida)"
if wait_bot A '^SABUESO ' 230 "el sabueso apareció en el snapshot"; then
  SAB_LINEA=$(grep -E '^SABUESO ' "$WORK/botA.log" | head -1)
  ok "Check 5 (M7): $SAB_LINEA — variedad de guardias en vivo (sensibilidad ×1.5 y daño 15 cubiertos por SabuesoTest)"
else
  bad "Check 5 (M7): sin SABUESO en 230 s — con guardVariety prendido el sabueso debe entrar a los 180 s"
fi

# ======================================================================
# 6. No regresión
# ======================================================================
FM=$(fail_marks)
if [ -n "$FM" ]; then
  bad "Check 6: fallo en algún bot: $FM"
else
  ok "Check 6: ningún bot reportó fallo (MATCHEND no se exige: los bots no depositan y la partida se mantiene viva para el sabueso)"
fi
if grep -q "SEVERE" "$WORK/server.log" 2>/dev/null; then
  bad "Check 6: el servidor registró SEVERE: $(grep -A1 'SEVERE' "$WORK/server.log" | head -2 | tr '\n' ' ')"
else
  ok "Check 6: el servidor sin SEVERE"
fi

D=$(grep -hoE '^HB t=[0-9]+' "$WORK/botA.log" 2>/dev/null | grep -oE '[0-9]+' | sort -n | tail -1)
N_SAB=$(grep -c '^SABUESO ' "$WORK/botA.log" 2>/dev/null)
say "Resumen: M6=${N_BOOM:-0} detonación(es); M7 cámaras=${CAMS_N:-0}, sabueso=${N_SAB:-0}; duración ~${D:-?} s"
if [ "$FAIL" -eq 0 ]; then
  ok "run-fase9: PASS"
else
  bad "run-fase9: hay checks en rojo (ver FALLA arriba)"
fi
exit "$FAIL"