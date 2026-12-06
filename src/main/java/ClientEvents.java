// Avisos del cliente a quien lo observe (la ventana). Puede ser null: la consola no lo usa.
public interface ClientEvents {

    // Una línea que llega del servidor.
    void serverMessage(String line);

    // Una línea que el cliente acaba de mandar.
    void clientMessage(String line);

    // El servidor ha confirmado la conexión.
    void connected(String ack);

    // El servidor ha fijado la dificultad.
    void difficulty(int zeros);

    // Ha llegado una petición de minado con su rango y su trama.
    void requestReceived(int from, int to, String data);

    // Avance de la búsqueda: probados, total y último número muestreado.
    void progress(int checked, int total, int lastNumber);

    // Este cliente ha mandado una solución.
    void solutionSent(int number);

    // La ronda ha terminado (ha llegado el end).
    void roundFinished();

    // El cliente se ha desconectado o no ha podido conectar.
    void disconnected(String reason);
}
