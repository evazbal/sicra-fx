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

# Reemplaza un JAR sin tocar el que esté usando un SiCRA abierto: copia a un temporal y renombra (mv es atómico
# y crea un archivo nuevo). Con «cp -f» se sobrescribía el mismo archivo y la JVM en marcha ya no encontraba sus
# clases (NoClassDefFoundError → la pantalla caía al respaldo Swing).
poner() {  # poner <jar origen> <destino>
    cp "$1" "$2.nuevo"
    mv -f "$2.nuevo" "$2"
}

copiar() {  # copiar <módulo> <nombre en Libs>
    local jar
    jar=$(ls "$1"/target/"$1"-*.jar | grep -v -E -- '-(sources|javadoc|tests)\.jar$' | head -1)
    poner "$jar" "$PINEAPPLE/Libs/$2"
    echo "  $jar -> $PINEAPPLE/Libs/$2"
}
copiar sicra-core sicra-core.jar
copiar sicra-fx sicra-fx.jar

# Librerías de ejecución de sicra-fx que Pineapple aún no tiene. Las demás (JFreeChart, jcommon, HikariCP,
# MariaDB, slf4j) ya están en Pineapple/Libs con la MISMA versión; JavaFX lo aporta el JRE (scope provided).
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
./mvnw -q -B -pl sicra-fx dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory="$TMP"
for lib in atlantafx-base fxgraphics2d ikonli-core ikonli-javafx ikonli-materialdesign2-pack; do
    jar=$(ls "$TMP"/"$lib"-[0-9]*.jar)
    poner "$jar" "$PINEAPPLE/Libs/$(basename "$jar")"
    echo "  $(basename "$jar") -> $PINEAPPLE/Libs/"
done
echo "Listo. Recompila Pineapple (ant jar) para que tome el JAR nuevo."
