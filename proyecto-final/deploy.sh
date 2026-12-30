#!/usr/bin/env bash
# Despliega server.jar en el VPS del juego (doc 10 §4.4b).
#
# Uso:
#   VPS_HOST=usuario@host bash deploy.sh              # compila y sube
#   VPS_HOST=usuario@host bash deploy.sh --no-build   # sube el jar ya compilado
#
# Sin credenciales ni IP en el repo: el destino sale de VPS_HOST. El sudo del
# VPS lo ejecuta y monitorea el dueño de la cuenta (doc 10 §4 y AGENTS.md).
set -euo pipefail

VPS_HOST="${VPS_HOST:-}"
if [ -z "$VPS_HOST" ]; then
  echo "Falta VPS_HOST (ej.: VPS_HOST=usuario@host bash deploy.sh)" >&2
  exit 2
fi

PROJ="$(cd "$(dirname "$0")" && pwd)"
JAR="$PROJ/server/target/server.jar"
DEST="/opt/crystalheist/server.jar"
TMP_REMOTE="/tmp/crystalheist-server.jar"

if [ "${1:-}" != "--no-build" ]; then
  (cd "$PROJ" && mvn -q -DskipTests package)
fi

if [ ! -f "$JAR" ]; then
  echo "No existe $JAR; corre sin --no-build" >&2
  exit 1
fi

echo "==> scp $JAR a $VPS_HOST:$TMP_REMOTE"
scp "$JAR" "$VPS_HOST:$TMP_REMOTE"

echo "==> instalar y reiniciar el servicio crystalheist"
ssh -t "$VPS_HOST" "sudo install -o crystal -g crystal -m 644 $TMP_REMOTE $DEST \
  && rm -f $TMP_REMOTE \
  && sudo systemctl restart crystalheist \
  && systemctl is-active crystalheist \
  && systemctl status --no-pager crystalheist | head -n 6"
