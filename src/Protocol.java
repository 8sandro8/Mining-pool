// Constantes y mensajes del protocolo. El formato de las respuestas está aquí para
// que el servidor y el cliente no puedan discrepar.
public final class Protocol {

    // Puerto por defecto del servidor (el del ejemplo de la clase 03).
    public static final int PORT = 3305;

    // Mensajes de conexión y de salida.
    public static final String CONNECT = "connect";
    public static final String EXIT = "exit";

    // Mensajes de la ronda de minado.
    public static final String NEW_REQUEST = "new_request";
    public static final String ACK = "ack";
    public static final String SOL = "sol";
    public static final String NOSOL = "nosol";
    public static final String END = "end";

    // Mensaje con el que el cliente manda una operación.
    public static final String OPERATION = "operation";

    // Cuántas operaciones forman una tanda para abrir una ronda.
    public static final int OPERATIONS_PER_BATCH = 3;

    // Respuesta de conexión: "ack - <n> total clients".
    private static final String ACK_PREFIX = "ack - ";
    private static final String ACK_SUFFIX = " total clients";

    // Cuántos ceros se piden: dos, como en el enunciado.
    public static final int DEFAULT_ZEROS = 2;

    // Límites de la dificultad que acepta el protocolo. Ojo: no subir MAX_ZEROS
    // sin revisar Round.rangeSize: el tamaño de un rango solo desborda el int a
    // partir de 8 ceros, pero el reparto de toda la ronda ya no cabe a partir de
    // 525 clientes con 5 ceros.
    public static final int MIN_ZEROS = 1;
    public static final int MAX_ZEROS = 5;

    // Mensaje de la dificultad: "difficulty <ceros>".
    public static final String DIFFICULTY = "difficulty";

    // Números por cliente con 1 o 2 ceros. Con 3 o más ceros el rango crece
    // (ver Round.rangeSize).
    public static final int BASE_RANGE_SIZE = 1000;

    // Cuántos hilos mineros buscan en paralelo en cada ronda.
    public static final int MINER_THREADS = 4;

    // Cada cuántos números se publica el avance de la búsqueda.
    public static final int PROGRESS_EVERY = 100;

    // Tiempo entre muestras del avance.
    public static final int PROGRESS_SAMPLE_MS = 200;

    // Operaciones de la trama que genera el servidor en cada ronda.
    public static final int TRAMA_OPERATIONS = 10;

    // Tiempo entre rondas: cinco minutos, como en el enunciado.
    public static final long ROUND_INTERVAL_MS = 300000;

    private Protocol() {
        // Clase de constantes: no se instancia.
    }

    // Monta la respuesta de conexión con el número de clientes que han hecho login.
    public static String ack(int total) {
        return ACK_PREFIX + total + ACK_SUFFIX;
    }

    // Indica si una línea es el ack del login.
    public static boolean isAck(String line) {
        return line.startsWith(ACK_PREFIX);
    }
}
