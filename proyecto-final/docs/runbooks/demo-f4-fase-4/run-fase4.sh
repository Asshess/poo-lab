#!/usr/bin/env bash
# Recorrido vivo de F4 fase 4 (PROMPT-F4 §8): menú de ajustes/pausa local (A4)
# y descubrimiento UDP LAN. «Recorrido vivo: menú de ajustes navegable con
# teclado (xd.py) + OCR de «Volumen»/«Controles»».
#
# Escenario 1 — Ajustes desde el menú principal (tecla S):
#   El cliente sin --mode arranca en el menú Solo/Online/Alojar. La tecla S
#   abre el SettingsView (modal, InputProcessor). Se navega con ↑/↓ y se entra
#   en «Ver controles» con ENTER; la pantalla de controles sale con la lista
#   de teclas (ControlsHelp). ESC vuelve al menú de ajustes y otro ESC lo
#   cierra (guarda audio.properties) y devuelve al menú principal.
#
# Escenario 2 — Descubrimiento LAN en loopback:
#   LanLoopback.java (este directorio) usa las clases REALES del cliente
#   (LanResponder + LanDiscovery) para cerrar el ciclo DISCOVER → OFFER →
#   parse en 127.0.0.1 con un puerto UDP efímero. Verifica el protocolo de
#   mensaje de doc 13 §4.4 de punta a punta. El broadcast de scan() y la
#   prueba LAN entre dos laptops los hace el usuario (doc 13 §4.5: el
#   aislamiento de clientes lo rompe; aquí loopback + test de protocolo).
#
# Cadena de verificación (checks):
#   1. (DURO)        Menú principal: OCR «Elige un modo» y SIN «Volumen».
#   2. (DURO)        S abre ajustes: OCR «Volumen» y «Ajustes».
#   3. (MEJOR ESFUERZO) Barras de volumen dibujadas: píxeles brillantes en las
#                    tres regiones de barra (geometría de scan_fase4.py).
#   4. (DURO)        Navegar a «Ver controles» (5×↓ + ENTER): OCR «Controles»
#                    y «Disparar» (la lista de ControlsHelp).
#   5. (DURO)        ESC + ESC cierran y vuelven al menú: OCR «Elige un modo»
#                    y SIN «Volumen».
#   6. (DURO)        LAN loopback: LanLoopback imprime LAN_LOOPBACK=OK.
#
# Lo que NO se verifica aquí (queda en docs/runbooks/checkpoint-F4-fase-4.md):
#   - Ajustes desde la pausa de la partida online (ESC → ENTER): reusa el mismo
#     SettingsView (verificado en el menú principal); el cableado de OnlineView
#     sigue el patrón RoomMenuView. Recorrido online completo = fases DoD.
#   - Broadcast LAN real entre dos laptops y el aislamiento de clientes
#     (doc 13 §4.5): los hace el usuario.
#   - Pantalla completa aplicada de verdad (el entorno Xvfb puede no soportar
#     cambiar el modo de vídeo; SettingsView.applyFullscreen es best effort).
#   - Audibilidad de nada (Xvfb sin sink de audio).
#
# Pré-requisito: `mvn -q verify` (o package) para tener client.jar.
# Uso: bash docs/runbooks/demo-f4-fase-4/run-fase4.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"
F2="$HERE/../demo-f2-fase-5"
WORK="${FASE4_WORK:-$HOME/.local/share/crystalheist/f4-fase-4}"
CAP="$HERE/capturas"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JC="${JAVAC:-/home/ashes/tools/temurin-21/bin/javac}"
XD="$F2/xd.py"
OCR="$F2/ocr_region.py"
SCAN="$HERE/scan_fase4.py"
LANHELPER="$HERE/lanhelper"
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
shot()  { import -window root "$CAP/$1"; }
# ocr <png> <x0> <y0> <x1> <y1> -> texto OCR de la región (relativa a ventana)
ocr()   { python3 "$OCR" "$CAP/$1" 0 36 "$2" "$3" "$4" "$5"; }

# ======================================================================
# 0. Jar, Xvfb y cliente (menú principal: sin --mode)
# ======================================================================
say "Preparando: jar del cliente y helper LAN"
rm -f "$WORK"/client-*.log "$WORK"/client-*.log.pid "$WORK"/xvfb.log "$WORK"/xvfb.pid
rm -f "$CAP"/*.png
[ -f "$PROJ/client/target/client.jar" ] \
  || { bad "falta client.jar: corre mvn -q package antes"; exit 1; }

# Compila el helper LAN contra el jar (clases Java puro, sin libGDX).
rm -rf "$WORK/lanhelper-classes"
mkdir -p "$WORK/lanhelper-classes"
if "$JC" -cp "$PROJ/client/target/client.jar" \
      -d "$WORK/lanhelper-classes" \
      "$LANHELPER/ve/ucab/crystalheist/client/LanLoopback.java" \
      >"$WORK/lanhelper-compile.log" 2>&1; then
  ok "Check 0a: helper LAN compilado contra client.jar"
else
  bad "Check 0a: no compiló el helper LAN: $(tail -3 "$WORK/lanhelper-compile.log")"
fi

start_xvfb
ok "Check 0b: Xvfb :95 arriba"

say "Cliente en el MENÚ PRINCIPAL (sin --mode)"
WIN=$(launch_client "client-menu.log") || exit 1
place "$WIN" 0
sleep 1.5
ok "Check 0c: ventana $WIN colocada en (0,36)"

# ======================================================================
# 1. Menú principal (baseline): «Elige un modo», sin «Volumen»
# ======================================================================
shot "01-menu.png"
TXT=$(ocr 01-menu.png 20 25 340 85)
if echo "$TXT" | grep -qi 'modo' && ! echo "$TXT" | grep -qi 'volumen'; then
  ok "Check 1: menú principal — OCR «$TXT» contiene «modo» y no «Volumen»"
else
  bad "Check 1: menú principal NO reconocido — OCR «$TXT» (esperaba «Elige un modo» sin «Volumen»)"
fi

# ======================================================================
# 2. S abre el menú de ajustes: «Volumen» + «Ajustes»
# ======================================================================
say "Tecla S → menú de ajustes"
press "$WIN" s
sleep 0.6
shot "02-ajustes.png"
TXT=$(ocr 02-ajustes.png 20 40 520 320)
if echo "$TXT" | grep -qi 'volumen' && echo "$TXT" | grep -qi 'ajustes'; then
  ok "Check 2: ajustes abiertos con S — OCR contiene «Volumen» y «Ajustes»"
else
  bad "Check 2: menú de ajustes NO abierto/reconocido — OCR «$TXT» (esperaba «Volumen»/«Ajustes»). ¿La tecla S llegó a la ventana? (focus de xd.py)"
fi

# ======================================================================
# 3. Barras de volumen dibujadas (mejor esfuerzo)
# ======================================================================
VB=$(python3 "$SCAN" volumebars "$CAP/02-ajustes.png" 0 36)
TOTAL=$(echo "$VB" | grep -oE 'total=[0-9]+' | cut -d= -f2)
if [ "${TOTAL:-0}" -ge 3000 ]; then
  ok "Check 3: barras de volumen dibujadas — $VB (total $TOTAL px brillantes ≥ 3000; geometría de scan_fase4.py)"
else
  warn "Check 3: barras de volumen poco claras ($VB, total ${TOTAL:-0} < 3000). Mejor esfuerzo: un audio.properties previo cambia los volúmenes; la lógica de pasos está en SettingsFormTest. ¿Las regiones de barra de scan_fase4.py casan con el render?"
fi

# ======================================================================
# 4. Navegar a «Ver controles» (5×↓ desde Volumen general) + ENTER
# ======================================================================
say "Navegar a «Ver controles»: 5×↓ + ENTER"
for _ in 1 2 3 4 5; do press "$WIN" down; done
press "$WIN" enter
sleep 0.6
shot "03-controles.png"
TXT=$(ocr 03-controles.png 20 40 520 220)
if echo "$TXT" | grep -qi 'controles' && echo "$TXT" | grep -qi 'disparar'; then
  ok "Check 4: pantalla de controles — OCR «$TXT» contiene «Controles» y «Disparar» (lista de ControlsHelp)"
else
  bad "Check 4: pantalla de controles NO alcanzada/reconocida — OCR «$TXT» (esperaba «Controles»/«Disparar»). ¿La navegación ↓+ENTER funcionó? ¿el cursor llegó a «Ver controles»?"
fi

# ======================================================================
# 5. ESC (volver a ajustes) + ESC (cerrar) → menú principal de nuevo
# ======================================================================
say "ESC + ESC: volver al menú de ajustes y cerrarlo"
press "$WIN" esc   # controles → ajustes
sleep 0.4
press "$WIN" esc   # ajustes → menú principal (close guarda audio.properties)
sleep 0.8
shot "04-vuelta-menu.png"
TXT=$(ocr 04-vuelta-menu.png 20 25 340 85)
if echo "$TXT" | grep -qi 'modo' && ! echo "$TXT" | grep -qi 'volumen'; then
  ok "Check 5: vuelta al menú principal — OCR «$TXT» contiene «modo» y ya no «Volumen» (ajustes cerrados)"
else
  bad "Check 5: NO volvió al menú principal — OCR «$TXT» (esperaba «Elige un modo» sin «Volumen»)"
fi

# ======================================================================
# 6. LAN loopback con las clases reales del cliente
# ======================================================================
say "Descubrimiento LAN en loopback (LanResponder + LanDiscovery reales)"
LANOUT=$("$J" -cp "$PROJ/client/target/client.jar:$WORK/lanhelper-classes" \
          ve.ucab.crystalheist.client.LanLoopback 2>"$WORK/lan.log")
LANRC=$?
if [ "$LANRC" -eq 0 ] && echo "$LANOUT" | grep -q 'LAN_LOOPBACK=OK'; then
  ok "Check 6: LAN loopback — $LANOUT (ciclo DISCOVER→OFFER→parse con las clases reales)"
else
  bad "Check 6: LAN loopback FALLÓ (rc=$LANRC) — salida «$LANOUT»; log: $(tail -3 "$WORK/lan.log")"
fi

# ======================================================================
say ""
if [ "$FAIL" -eq 0 ]; then
  ok "RECORRIDO F4 FASE 4 COMPLETO: sin fallos duros (los AVISOS son mejor esfuerzo; ver arriba)."
else
  bad "RECORRIDO F4 FASE 4 CON FALLOS (ver FALLA arriba)."
fi
exit "$FAIL"