#!/usr/bin/env bash
# DoD final de F2 (PROMPT-F2 §5 fase 6; plan 03 línea 94):
# «tres clientes se mueven, disparan y se hacen daño, en LAN real o con
# localhost».
#
# Escenario de combate (Xvfb :95; ventanas 768x448 en x=0/768/1536, y=36):
#   server.jar --port 5555 + 3 clientes online: Ana (SHOOTER, anfitriona =
#   primero en llegar, decisión 8/9), Luis (TANK) y Sofi (SABOTEUR).
#   La anfitriona pulsa M -> estilo ABIERTO («plazas y mucho cruce de
#   disparos»). Los spawns son fijos (MapTemplate): Ana (15,2), Luis (2,9)
#   y Sofi (28,9) — Luis y Sofi comparten la fila 9 y entre ellos queda el
#   Núcleo (15,9), que es piso (marcador, no tile): el proyectil pasa por
#   encima (probado en fase 3 con vault01, cuya fila 9 también es libre).
#
#   Al empezar la partida el servidor loguea semilla y estilo. GenMap
#   regenera la cuadrícula exacta y se inspecciona la fila 9, col 3..27:
#     - '#' (muro): el proyectil muere (pierce 0) -> reinicio y reintento.
#     - '+' (crate, HP 3): cae con un disparo (daño 8-10) pero el
#       proyectil muere igual -> la descarga de 4 por lado abre el carril.
#   Medición: barras de vida (measure_hp.py, FLOOR_A #223047 sobre fondo
#   negro, y_screen 20..28). Esperado con la fila libre:
#     Luis (TANK, 140 HP) recibe 10 (daño SABOTEUR): 160 -> ~149 px
#     Sofi (SABOTEUR, 100 HP) recibe 8 (daño TANK): 160 -> ~147 px
#   Con la descarga completa (4 impactos por lado) los HP quedan por encima
#   de maxHp/3, así que el relleno sigue siendo FLOOR_A y la medición es
#   estable. El movimiento de los 3 ya quedó verificado en el livecheck de
#   fase 5 (1061/1073/417 px); aquí Sofi además se gira al oeste con un
#   toque breve de A antes de disparar (J dispara hacia el facing).
#
#   Probabilidad medida de fila 9 sin muros: ABIERTO 6/30 semillas (~20 %),
#   LABERINTO 0/20, CRUCES 3/30. Con hasta 20 intentos la probabilidad de
#   éxito acumulado es ~99 %; cada intento dura ~25 s.
#
# Uso: bash run-dod-combate.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
HERE5="$(cd "$HERE/../demo-f2-fase-5" && pwd)"
PROJ="$(cd "$HERE/../../.." && pwd)"   # docs/runbooks/cierre-f6 -> proyecto-final
WORK="${DOD_WORK:-$HOME/.local/share/crystalheist/dod-f6}"
CAP="$HERE/capturas"
J="${JAVA:-/home/ashes/tools/temurin-21/bin/java}"
JAVAC="$(dirname "$J")/javac"
export DISPLAY=:95
mkdir -p "$WORK" "$CAP"
MAX_INTENTOS="${DOD_INTENTOS:-20}"

# Jars con ruta ABSOLUTA: el CWD del subshell no debe importar (una corrida
# anterior falló con "Unable to access jarfile" al pasar a segundo plano).
SERVER_JAR="$PROJ/server/target/server.jar"
CLIENT_JAR="$PROJ/client/target/client.jar"
for jar in "$SERVER_JAR" "$CLIENT_JAR"; do
  [ -f "$jar" ] || { echo "FALLO: no existe $jar (corre mvn -q package)"; exit 4; }
done

# Candado: una sola instancia (dos a la vez pelean por $WORK y los pidfiles).
LOCK="$WORK/.lock"
if [ -e "$LOCK" ] && kill -0 "$(cat "$LOCK" 2>/dev/null)" 2>/dev/null; then
  echo "FALLO: otro run-dod-combate está activo (pid $(cat "$LOCK"))"; exit 3
fi
echo $$ > "$LOCK"
trap 'rm -f "$LOCK"' EXIT

say() { echo "==> $*"; }

# Matar por pidfile (guardado al lanzar): los patrones de pkill -f coinciden
# con el texto del comando que lanza el script y matarían la shell padre.
stop_all() {
  local pidfile pid
  for pidfile in "$WORK"/*.log.pid "$WORK"/server-*.pid; do
    [ -e "$pidfile" ] || continue
    pid=$(cat "$pidfile" 2>/dev/null)
    [ -n "$pid" ] && kill -9 "$pid" 2>/dev/null
    rm -f "$pidfile"
  done
  sleep 0.4
}

start_xvfb() {
  if [ -f "$WORK/xvfb.pid" ]; then
    kill -9 "$(cat "$WORK/xvfb.pid")" 2>/dev/null
    rm -f "$WORK/xvfb.pid"
  fi
  sleep 0.6
  setsid Xvfb :95 -screen 0 2400x520x24 -nolisten tcp >"$WORK/xvfb.log" 2>&1 < /dev/null &
  echo "$!" > "$WORK/xvfb.pid"
  sleep 1.5
}

list_windows() { python3 "$HERE5/xd.py" windows 2>/dev/null | grep -oE '0x[0-9a-f]+' | sort; }

launch_client() { # <log> <args...> -> imprime el wid de la ventana nueva
  local log="$1"; shift
  local before after new
  before=$(list_windows)
  (cd "$PROJ" && exec "$J" -jar "$CLIENT_JAR" "$@") \
      > "$WORK/$log" 2>&1 < /dev/null &
  echo "$!" > "$WORK/$log.pid"
  for i in $(seq 1 80); do
    after=$(list_windows)
    new=$(comm -13 <(echo "$before") <(echo "$after") | tail -1)
    if [ -n "$new" ]; then
      echo "$new"
      return 0
    fi
    sleep 0.25
  done
  echo "FALLO: no apareció ventana de $log" >&2
  cat "$WORK/$log" >&2
  return 1
}

place() { python3 "$HERE5/xd.py" place "$1" "$2" 36 >/dev/null; }
press() { python3 "$HERE5/xd.py" key "$1" "$2" "${3:-80}" 1 >/dev/null; sleep 0.28; }
shot()  { import -window root "$CAP/$1"; }
hp()    { python3 "$HERE/measure_hp.py" "$CAP/$1" "$2"; }
white() { python3 "$HERE/white_pixels.py" "$CAP/$1" "$2"; }

# Un intento: 0 si la partida empezó y la fila 9 no tiene muros,
# 1 si falló el arranque, 2 si la fila 9 tiene muros (reintentar).
intentar() {
  local n="$1"
  say "intento $n/$MAX_INTENTOS"
  stop_all
  (cd "$PROJ" && exec setsid "$J" -jar "$SERVER_JAR" --port 5555) \
      > "$WORK/server-$n.log" 2>&1 < /dev/null &
  echo "$!" > "$WORK/server-$n.pid"
  for i in $(seq 1 40); do ss -ltn 2>/dev/null | grep -q ":5555 " && break; sleep 0.25; done

  W_A=$(launch_client "a-$n.log" --mode online --host 127.0.0.1 --port 5555 --name Ana) || return 1
  place "$W_A" 0; sleep 0.3
  W_L=$(launch_client "l-$n.log" --mode online --host 127.0.0.1 --port 5555 --name Luis) || return 1
  place "$W_L" 768; sleep 0.3
  W_S=$(launch_client "s-$n.log" --mode online --host 127.0.0.1 --port 5555 --name Sofi) || return 1
  place "$W_S" 1536
  sleep 2.0

  # Anfitriona (Ana): M -> ABIERTO; clases (A/D cursan, J elige) y listos (R)
  press "$W_A" m
  press "$W_A" j                                  # SHOOTER
  press "$W_L" d; press "$W_L" j                  # TANK
  press "$W_S" d; press "$W_S" d; press "$W_S" j  # SABOTEUR
  press "$W_A" r; press "$W_L" r; press "$W_S" r
  sleep 4.6                                       # countdown 3 s + margen

  local line
  line=$(grep "partida empezó" "$WORK/server-$n.log" | tail -1)
  SEED=$(echo "$line" | sed -nE 's/.*semilla ([0-9]+).*/\1/p')
  ESTILO=$(echo "$line" | sed -nE 's/.*estilo ([A-Z]+).*/\1/p')
  RESPALDO=0
  echo "$line" | grep -q "mapa de respaldo" && RESPALDO=1
  if [ -z "$SEED" ] || [ -z "$ESTILO" ]; then
    say "sin log de partida: $line"
    return 1
  fi

  # Cuadrícula exacta: la regenera GenMap con la semilla del log; si el
  # servidor cayó al respaldo (vault01) la semilla no cambia su cuadrícula.
  local row9
  if [ "$RESPALDO" = "1" ]; then
    say "mapa de respaldo vault01 (fila 9 libre por diseño, fase 3)"
    row9=$(sed -n '10p' "$PROJ/core/src/main/resources/maps/vault01.txt")
    cp "$PROJ/core/src/main/resources/maps/vault01.txt" "$WORK/grid-$n.txt"
  else
    "$J" -cp "$PROJ/core/target/classes:$WORK" GenMap "$SEED" "$ESTILO" \
        > "$WORK/grid-$n.txt"
    row9=$(tail -n +2 "$WORK/grid-$n.txt" | sed -n '10p')
  fi
  ROW9="${row9:3:25}"
  say "semilla $SEED · estilo $ESTILO · respaldo $RESPALDO · fila 9 col 3..27: $ROW9"
  if [[ "$ROW9" == *"#"* ]]; then
    say "fila 9 con muro: el proyectil moriría — reiniciar y reintentar"
    return 2
  fi
  return 0
}

start_xvfb
say "PROJ=$PROJ · SERVER_JAR=$SERVER_JAR · intentos máx $MAX_INTENTOS"
"$JAVAC" -cp "$PROJ/core/target/classes" -d "$WORK" "$HERE5/GenMap.java" >/dev/null 2>&1

OK=0
INTENTO=0
while [ "$INTENTO" -lt "$MAX_INTENTOS" ] && [ "$OK" = "0" ]; do
  INTENTO=$((INTENTO + 1))
  intentar "$INTENTO" || continue

  # ---- partida con fila 9 sin muros: medir barras y descargar ----
  cp "$WORK/grid-$INTENTO.txt" "$CAP/mapa-grid.txt"
  shot "dod-match-t0.png"
  HP_L0=$(hp dod-match-t0.png 768)
  HP_S0=$(hp dod-match-t0.png 1536)
  say "barras antes: Luis ${HP_L0} px · Sofi ${HP_S0} px"

  # Sofi mira al oeste (toque breve de A); Luis ya mira al este (facing inicial)
  press "$W_S" a 220
  press "$W_S" j 60                     # primer disparo (viaje ~1,3 s a 20 casillas/s)
  sleep 0.45
  shot "dod-shot-vuelo.png"             # proyectil en vuelo (~col 12-19, ventana de Luis)

  # Resto de la descarga: 3 ráfagas más por lado (Ana también dispara, al
  # este). Los crates caen con un impacto; cada J respeta el cooldown
  # (0,33-0,5 s) con intervalos de ~0,8 s, así que todos disparan.
  for k in 1 2 3; do
    press "$W_S" j 60
    press "$W_L" j 60
    press "$W_A" j 60
    sleep 0.5
  done
  sleep 2.2
  shot "dod-match-t2.png"
  HP_L1=$(hp dod-match-t2.png 768)
  HP_S1=$(hp dod-match-t2.png 1536)
  DL=$((HP_L0 - HP_L1))
  DS=$((HP_S0 - HP_S1))
  say "barras después: Luis ${HP_L1} px (−${DL}) · Sofi ${HP_S1} px (−${DS})"

  WP=$(white dod-shot-vuelo.png 768 2>/dev/null || echo 0)
  if [ "${WP:-0}" -gt 20 ]; then
    say "proyectil en vuelo: $WP px blancos en la ventana de Luis"
  else
    say "AVISO (informativo): proyectil no distinguido en la captura ($WP px blancos)"
  fi

  if [ "$DL" -ge 5 ] && [ "$DS" -ge 5 ]; then
    OK=1
    say "DoD combate OK (intento $INTENTO): Sofi dañó a Luis −${DL} px; Luis dañó a Sofi −${DS} px"
    {
      echo "intento=$INTENTO semilla=$SEED estilo=$ESTILO respaldo=$RESPALDO"
      echo "fila9=${ROW9}"
      echo "Luis: ${HP_L0} -> ${HP_L1} px (-${DL})"
      echo "Sofi: ${HP_S0} -> ${HP_S1} px (-${DS})"
      echo "proyectil_en_vuelo_px_blancos=${WP:-0}"
    } > "$CAP/resumen.txt"
  else
    say "sin daño medible (¿crates sobrantes o timing?): reintentar"
  fi
done

stop_all
if [ -f "$WORK/xvfb.pid" ]; then
  kill -9 "$(cat "$WORK/xvfb.pid")" 2>/dev/null
  rm -f "$WORK/xvfb.pid"
fi

echo
if [ "$OK" = "1" ]; then
  echo "DOD COMBATE F2: TODO OK (intento $INTENTO/$MAX_INTENTOS)"
else
  echo "DOD COMBATE F2: HAY FALLAS (sin daño en $MAX_INTENTOS intentos)"
  exit 1
fi