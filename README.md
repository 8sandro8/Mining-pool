# Mining pool

Práctica de PSP: un servidor reparte rangos de números y varios clientes buscan
el número que hace que el hash de una trama empiece por ceros.

## Requisitos

- JDK 25.
- Conexión a internet la primera vez: el wrapper descarga Maven 3.9.16 y las
  librerías de JavaFX.
- En Windows, usa `mvnw.cmd` en lugar de `./mvnw`.

## Compilar

```bash
./mvnw clean compile
```

## Arrancar el servidor

```bash
java -cp target/classes MiningServer 3305 5 3
```

Los tres argumentos son opcionales: puerto (3305), segundos entre rondas (300)
y ceros de dificultad (2).

## Arrancar un cliente de consola

```bash
java -cp target/classes MiningClient localhost 3305 0
```

Los tres argumentos son opcionales: host (localhost), puerto (3305) y número de
operaciones (0).

## Arrancar la ventana del cliente

```bash
./mvnw javafx:run -Djavafx.args="localhost 3305 0"
```

Los tres argumentos son opcionales: host (localhost), puerto (3305) y número de
operaciones (0). Si no se pasa `-Djavafx.args`, la ventana usa
`localhost 3305 0`. Arranca primero el servidor y pulsa **Conectar**.

## Arrancar la ventana del servidor

```bash
./mvnw javafx:run@server-window -Djavafx.args="3305 300 2"
```

Los tres argumentos son opcionales: puerto (3305), segundos entre rondas (300)
y ceros de dificultad (2). `./mvnw javafx:run` sigue abriendo la ventana del
cliente.
