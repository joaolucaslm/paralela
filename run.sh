#!/usr/bin/env bash
# Executa o programa (compila antes se necessário). Rode a partir da raiz do projeto:
#   ./run.sh contar amostras/MobyDick.txt whale
set -euo pipefail
DIR="$(cd "$(dirname "$0")" && pwd)"
source "$DIR/scripts/encontrar-jdk.sh"
[ -f "$DIR/out/paralela.jar" ] || "$DIR/build.sh"
exec "$JDK_BIN/java" -Xmx3g -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -jar "$DIR/out/paralela.jar" "$@"
