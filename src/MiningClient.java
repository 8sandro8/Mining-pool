import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;

// Cliente mínimo del pool: se conecta, hace login y se desconecta.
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

            out.println(Protocol.EXIT);
            socket.close();
        } catch (IOException e) {
            System.out.println("No se ha podido conectar con " + host + ":" + port);
        }
    }
}
