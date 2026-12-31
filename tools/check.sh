#!/bin/sh
# Mismas comprobaciones que CI, una tarea de Gradle por invocación.
set -u

root=$(git rev-parse --show-toplevel 2>/dev/null) || {
    echo "ERROR: ejecuta este guion dentro del repositorio." >&2
    exit 1
}
cd "$root" || exit 1

if [ -z "${CI:-}" ]; then
    exec 9>/tmp/lockin-gradle.lock
    if ! flock 9; then
        echo "ERROR: no se pudo obtener el candado de Gradle." >&2
        exit 1
    fi
fi

# Los procesos de Gradle no deben heredar el candado: seguirían reteniéndolo al terminar.
gradle() {
    ./gradlew "$@" 9>&-
}

available_mb() {
    LC_ALL=C free -m | awk '/^Mem:/ {print $7}'
}

check_memory() {
    [ -n "${CI:-}" ] && return 0
    if [ "$(available_mb)" -lt 3000 ]; then
        # Puede ser el Gradle de la tarea anterior.
        gradle --stop >/dev/null 2>&1
        sleep 2
    fi
    if ! [ "$(available_mb)" -ge 3000 ]; then
        echo "ERROR: hay menos de 3000 MB de memoria disponible; libera memoria y reintenta." >&2
        exit 1
    fi
}

trap 'gradle --stop >/dev/null 2>&1' EXIT
trap 'exit 130' HUP INT TERM

for task in spotlessCheck detekt test lintDebug :app:assembleDebugAndroidTest koverVerify :app:assembleDebug; do
    check_memory
    echo "==> $task"
    if ! gradle "$task"; then
        echo "ERROR: falló $task." >&2
        exit 1
    fi
done
