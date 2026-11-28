import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicInteger;

// Cliente del pool: se conecta, hace login y mina las rondas que le manden.
public final class MiningClient {

    public static void main(String[] args) {
        String host = "localhost";
        int port = Protocol.PORT;

        if (args.length > 0) {
            host = args[0];
        }
        if (args.length > 1) {
            port = Integer.parseInt(args[1]);
        }

        try {
            Socket socket = new Socket(host, port);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true);

            out.println(Protocol.CONNECT);
            System.out.println("El servidor responde: " + in.readLine());

            // 1 = seguir buscando, 0 = parar.
            AtomicInteger stop = new AtomicInteger(1);
            Miner minero = null;

            while (true) {
                String line = in.readLine();
                if (line == null) {
                    // El servidor ha cerrado la conexión: el cliente termina.
                    break;
                }

                if (line.startsWith(Protocol.NEW_REQUEST + " ")) {
                    Peticion peticion = leerPeticion(line);
                    if (peticion == null) {
                        // Petición que no se entiende: se ignora.
                        continue;
                    }
                    // Parar el minero anterior antes de empezar el nuevo.
                    if (minero != null) {
                        stop.set(0);
                        minero.join();
                    }
                    out.println(Protocol.ACK);
                    out.flush();
                    stop.set(1);
                    minero = new Miner(peticion.desde, peticion.hasta, peticion.trama,
                            Protocol.DEFAULT_ZEROS, out, stop);
                    minero.start();
                } else if (Protocol.END.equals(line)) {
                    // La ronda ha terminado: el minero para, el cliente sigue leyendo.
                    stop.set(0);
                    if (minero != null) {
                        minero.join();
                    }
                }
            }

            stop.set(0);
            socket.close();
        } catch (IOException e) {
            System.out.println("No se ha podido conectar con " + host + ":" + port);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // Los datos de una petición de minado.
    private static final class Peticion {
        private final int desde;
        private final int hasta;
        private final String trama;

        Peticion(int desde, int hasta, String trama) {
            this.desde = desde;
            this.hasta = hasta;
            this.trama = trama;
        }
    }

    // Lee una petición "new_request <ini>-<fin> <trama>". Si no se entiende, null.
    private static Peticion leerPeticion(String line) {
        String[] partes = line.split(" ", 3);
        if (partes.length < 3) {
            return null;
        }
        String[] rango = partes[1].split("-");
        if (rango.length < 2) {
            return null;
        }
        try {
            return new Peticion(Integer.parseInt(rango[0]), Integer.parseInt(rango[1]), partes[2]);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
