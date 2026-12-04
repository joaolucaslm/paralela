#!/usr/bin/env bash
# Compila o projeto e gera out/paralela.jar
set -euo pipefail
cd "$(dirname "$0")"
source scripts/encontrar-jdk.sh
echo "Usando JDK: $JDK_BIN"

rm -rf out
mkdir -p out/classes
find src -name '*.java' | sed 's/.*/"&"/' > out/fontes.txt
"$JDK_BIN/javac" -encoding UTF-8 --release 17 -Xlint:deprecation,unchecked \
    -d out/classes -cp lib/jocl-2.0.4.jar @out/fontes.txt

# kernel OpenCL vai junto no classpath
(cd src && find . -name '*.cl') | while read -r f; do
    mkdir -p "out/classes/$(dirname "$f")"
    cp "src/$f" "out/classes/$f"
done

printf 'Class-Path: ../lib/jocl-2.0.4.jar\n' > out/MANIFEST.MF
"$JDK_BIN/jar" --create --file out/paralela.jar --manifest out/MANIFEST.MF --main-class paralela.Main -C out/classes .
echo "OK: out/paralela.jar"
