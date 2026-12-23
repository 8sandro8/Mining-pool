// Avisos del servidor a quien lo observe (la ventana). Puede ser null: la consola no lo usa.
public interface ServerEvents {

    // Un cliente ha entrado en la lista de conectados.
    void clientConnected(int number);

    // Un cliente ha salido de la lista de conectados.
    void clientDisconnected(int number);

    // Se abre una ronda con su trama y el número de clientes listos.
    void roundStarted(String data, int clients);

    // Se va a mandar el new_request de un cliente: su número y su rango.
    void requestSent(int clientNumber, int from, int to);

    // Una solución válida ha cerrado la ronda.
    void solutionFound(int clientNumber, int number);

    // La ronda se ha quedado sin nadie buscando y sin solución.
    void roundWithoutSolution();
}
