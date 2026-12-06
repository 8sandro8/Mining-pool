#!/bin/bash
# Compila el núcleo y la ventana del cliente y la arranca (sin Maven ni Gradle).
# Uso: JAVAFX_SDK=/ruta/javafx-sdk-25.0.5.1/lib bash src/ui/run.sh [host] [puerto] [operaciones]
set -e

# Se puede lanzar desde cualquier carpeta: esto nos lleva a la raíz del repo.
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
cd "$ROOT"

SDK=$JAVAFX_SDK
if [ -z "$SDK" ]; then
  SDK=$ROOT/src/ui/lib/javafx-sdk-25.0.5.1/lib
fi
if [ ! -d "$SDK" ]; then
  echo "No encuentro el SDK de JavaFX en $SDK"
  echo "Descarga OpenJFX 25.0.5.1 (Linux x64, SDK) de https://gluonhq.com/products/javafx/"
  echo "y exporta JAVAFX_SDK=/ruta/javafx-sdk-25.0.5.1/lib"
  exit 1
fi

OUT=$ROOT/out
MODULES=javafx.controls,javafx.fxml

mkdir -p "$OUT"

# Núcleo: sin JavaFX.
javac -Xlint:all -d "$OUT" src/*.java

# Ventana: con el SDK en el module-path.
javac -Xlint:all --module-path "$SDK" --add-modules "$MODULES" \
      -cp "$OUT" -d "$OUT" src/ui/*.java

# El FXML tiene que estar en la carpeta de salida, junto a las clases.
cp src/ui/client-view.fxml "$OUT"

exec java --enable-native-access=javafx.graphics \
     --module-path "$SDK" --add-modules "$MODULES" -cp "$OUT" Launcher "$@"
