# Mining pool (AA1 de PSP)

Práctica de PSP: un servidor reparte rangos de números entre varios clientes y
cada cliente busca el número que hace que el hash MD5 de una trama empiece por
ceros.

El proyecto tiene estas partes:

- `MiningServer`: el servidor. Abre el puerto, abre una ronda cada intervalo,
  reparte los rangos y valida las soluciones.
- `MiningClient`: el cliente de consola. Se conecta, mina y manda la solución.
- La ventana del cliente: se conecta al servidor y muestra el progreso.
- La ventana del servidor: arranca y para el servidor y muestra las conexiones,
  los paquetes que va a mandar y las soluciones encontradas.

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

## Cómo se usa

1. Compila el proyecto.
2. Arranca el servidor, en consola o con su ventana.
3. Arranca uno o varios clientes, en consola o con su ventana, en el mismo
   puerto.
4. El servidor manda una trama y un rango a cada cliente; cuando un cliente
   encuentra una solución válida, el servidor cierra la ronda y avisa a todos.
