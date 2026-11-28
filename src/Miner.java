import java.io.PrintWriter;
import java.util.concurrent.atomic.AtomicInteger;

// Busca la solución en un rango de números. Un hilo por cliente.
public final class Miner implements Runnable {

    private final int from;
    private final int to;
    private final String data;
    private final int zeros;
    private final PrintWriter out;
    private final AtomicInteger stop;
    private final Thread thread;

    public Miner(int from, int to, String data, int zeros, PrintWriter out, AtomicInteger stop) {
        this.from = from;
        this.to = to;
        this.data = data;
        this.zeros = zeros;
        this.out = out;
        this.stop = stop;
        this.thread = new Thread(this);
    }

    // Arranca el hilo del minero.
    public void start() {
        thread.start();
    }

    // Espera a que termine el hilo del minero.
    public void join() throws InterruptedException {
        thread.join();
    }

    @Override
    public void run() {
        for (int number = from; number <= to; number++) {
            if (stop.get() == 0) {
                // El servidor avisó de que la ronda terminó: no se busca más.
                return;
            }
            if (HashCalculator.validate(number, data, zeros)) {
                out.println(Protocol.SOL + " " + number);
                out.flush();
                return;
            }
        }
        if (stop.get() == 1) {
            // Se ha agotado el rango sin encontrar nada.
            out.println(Protocol.NOSOL);
            out.flush();
        }
    }
}
