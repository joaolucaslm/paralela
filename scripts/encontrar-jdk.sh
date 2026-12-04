# Define JDK_BIN com a pasta bin de um JDK 17+ (JAVA_HOME, PATH ou ~/.jdks).
_tem_javac() { [ -x "$1/javac" ] || [ -x "$1/javac.exe" ]; }

JDK_BIN=""
if [ -n "${JAVA_HOME:-}" ] && _tem_javac "$JAVA_HOME/bin"; then
    JDK_BIN="$JAVA_HOME/bin"
elif command -v javac >/dev/null 2>&1; then
    JDK_BIN="$(dirname "$(command -v javac)")"
else
    for d in $(ls -d "$HOME"/.jdks/*/bin 2>/dev/null | sort -r); do
        if _tem_javac "$d"; then JDK_BIN="$d"; break; fi
    done
fi
if [ -z "$JDK_BIN" ]; then
    echo "JDK 17+ não encontrado. Instale um JDK ou defina JAVA_HOME." >&2
    exit 1
fi
