# Mining pool

Práctica de PSP: un servidor reparte rangos de números y varios clientes buscan
el número que hace que el hash de una trama empiece por ceros.

## Requisitos

- JDK 25.
- El proyecto trae el wrapper de Maven. La primera vez descarga Maven 3.9.16.

## Compilar

```bash
./mvnw clean compile
```

## Arrancar el servidor

```bash
java -cp target/classes MiningServer 3305 5 3
```

Los argumentos son el puerto, los segundos entre rondas y los ceros de
dificultad.

## Arrancar un cliente de consola

```bash
java -cp target/classes MiningClient localhost 3305 0
```

Los argumentos son el host, el puerto y el número de operaciones.

## Arrancar la ventana del cliente

```bash
./mvnw javafx:run -Djavafx.args="localhost 3305 0"
```

Los argumentos de la ventana son el host, el puerto y el número de operaciones.
Si no se pasa `-Djavafx.args`, la ventana usa `localhost 3305 0`. Arranca
primero el servidor y pulsa **Conectar**.
