#!/usr/bin/env bash
# Compila SiCRA-FX y copia sus JAR a Pineapple/Libs, de donde los toma la compilación Ant de Pineapple
# (y, vía dist/lib, el paquete de instalación y la actualización automática).
#
# Uso: ./instalar-en-pineapple.sh [ruta de Pineapple]   (por omisión ../Pineapple)
set -euo pipefail
cd "$(dirname "$0")"
PINEAPPLE="${1:-../Pineapple}"
[ -d "$PINEAPPLE/Libs" ] || { echo "No encuentro $PINEAPPLE/Libs" >&2; exit 1; }

./mvnw -q -B install

copiar() {  # copiar <módulo> <nombre en Libs>
    local jar
    jar=$(ls "$1"/target/"$1"-*.jar | grep -v -E -- '-(sources|javadoc|tests)\.jar$' | head -1)
    cp -f "$jar" "$PINEAPPLE/Libs/$2"
    echo "  $jar -> $PINEAPPLE/Libs/$2"
}
copiar sicra-core sicra-core.jar
echo "Listo. Recompila Pineapple (ant jar) para que tome el JAR nuevo."
