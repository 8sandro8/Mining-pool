// Constantes y mensajes del protocolo. El formato de las respuestas está aquí para
// que el servidor y el cliente no puedan discrepar.
public final class Protocol {

    // Puerto por defecto del servidor (el del ejemplo de la clase 03).
    public static final int PORT = 3305;

    // Mensajes de conexión y de salida.
    public static final String CONNECT = "connect";
    public static final String EXIT = "exit";

    // Respuesta de conexión: "ack - <n> total clients".
    private static final String ACK_PREFIX = "ack - ";
    private static final String ACK_SUFFIX = " total clients";

    private Protocol() {
        // Clase de constantes: no se instancia.
    }

    // Monta la respuesta de conexión con el número de clientes que han hecho login.
    public static String ack(int total) {
        return ACK_PREFIX + total + ACK_SUFFIX;
    }
}
