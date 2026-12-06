# Ventana del cliente

Ventana JavaFX **opcional** para ver lo que hace el cliente: los mensajes que llegan del
servidor, los que manda, la dificultad, el rango asignado, el último número muestreado y una
barra de progreso. El núcleo (`src/*.java`) no depende de JavaFX: compila y funciona sin esta
ventana.

## Ficheros

- `Launcher.java`: el `main` que arranca JavaFX con `Application.launch(ClientWindow.class, args)`.
- `ClientWindow.java`: carga `client-view.fxml`, monta la escena de 640 x 480 y cierra el cliente en `stop()`.
- `ClientWindowController.java`: el controlador; implementa `ClientEvents` y actualiza la interfaz solo con `Platform.runLater`.
- `client-view.fxml`: la vista (se puede abrir en Scene Builder).
- `run.sh`: compila el núcleo y la ventana, copia el FXML y la arranca.

## Requisito: SDK de OpenJFX 25.0.5.1

JavaFX no viene en el JDK 25. Hay que descargar el SDK de Gluon:

- Página: <https://gluonhq.com/products/javafx/>
- Versión: JavaFX 25.0.5.1, Linux x64, SDK (`openjfx-25.0.5.1_linux-x64_bin-sdk.zip`).
- sha256 del zip: `eb86d680f2f0a6f8bfb856229bfde88bdde891b22cd37624beb1230ffb67efd4`

Es una dependencia externa que no se vio en clase. Descomprímela
fuera de la entrega y apunta `JAVAFX_SDK` a su carpeta `lib`:

```bash
export JAVAFX_SDK=/ruta/a/javafx-sdk-25.0.5.1/lib
```

## Compilar y ejecutar con el script

Desde la raíz del repositorio (el script resuelve la raíz él solo, así que también vale
lanzarlo desde cualquier carpeta):

```bash
JAVAFX_SDK=/ruta/a/javafx-sdk-25.0.5.1/lib bash src/ui/run.sh
```

Los argumentos son host, puerto y operaciones, en el mismo orden y con los mismos valores por
defecto que `MiningClient.main` (`localhost`, `3305`, `0`). Se precargan en los campos y el
botón **Conectar** permite reintentar:

```bash
JAVAFX_SDK=/ruta/a/javafx-sdk-25.0.5.1/lib bash src/ui/run.sh localhost 3305 0
```

## Compilar y ejecutar a mano

```bash
# 1) Núcleo (sin JavaFX)
javac -Xlint:all -d out src/*.java

# 2) Ventana (con el SDK en el module-path)
javac -Xlint:all --module-path "$JAVAFX_SDK" --add-modules javafx.controls,javafx.fxml \
      -cp out -d out src/ui/*.java

# 3) El FXML tiene que estar en out/, junto a las clases
cp src/ui/client-view.fxml out/

# 4) Arrancar
java --enable-native-access=javafx.graphics \
     --module-path "$JAVAFX_SDK" --add-modules javafx.controls,javafx.fxml \
     -cp out Launcher localhost 3305 0
```

## Servidor

Antes de pulsar **Conectar**, arranca el servidor en otra terminal (el puerto por defecto es
3305; los argumentos son puerto, segundos entre rondas y ceros):

```bash
java -cp out MiningServer 3305 5 4
```

Con dificultad 4 o 5 la barra se ve moverse; con 2 ceros la ronda suele acabar en seguida.

## Notas

- El **último número muestreado** es una muestra de cualquiera de los 4 mineros: puede saltar
  entre sub-rangos y no se corrige.
- Si la ronda la cierra otro cliente, la barra no llega al 100 %: es normal.
- Al cerrar la ventana se para el cliente y se cierra el socket; el hilo del cliente es daemon,
  así que cerrar mientras conecta a una IP que no responde tampoco deja el proceso colgado.
