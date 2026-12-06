import java.util.concurrent.atomic.AtomicInteger;

// Busca la solución en su trozo del rango. Cada minero es un hilo del equipo.
public final class Miner implements Runnable {

    private final int from;
    private final int to;
    private final String data;
    private final int zeros;
    private final SocketWriter writer;
    private final AtomicInteger stop;
    private final AtomicInteger pending;
    private final ClientEvents events;
    private final AtomicInteger checked;
    private final AtomicInteger lastNumber;
    private final Thread thread;

    public Miner(int from, int to, String data, int zeros, SocketWriter writer,
                 AtomicInteger stop, AtomicInteger pending, ClientEvents events,
                 AtomicInteger checked, AtomicInteger lastNumber) {
        this.from = from;
        this.to = to;
        this.data = data;
        this.zeros = zeros;
        this.writer = writer;
        this.stop = stop;
        this.pending = pending;
        this.events = events;
        this.checked = checked;
        this.lastNumber = lastNumber;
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

    // Si el hilo del minero sigue vivo.
    public boolean isAlive() {
        return thread.isAlive();
    }

    @Override
    public void run() {
        // Números probados desde la última publicación del avance.
        int sincePublish = 0;
        int lastTested = from;

        for (int number = from; number <= to; number++) {
            if (stop.get() == 0) {
                // La ronda terminó o el grupo se paró: el minero sale sin
                // bajar el contador, para que nadie mande un nosol.
                publishRemainder(sincePublish, lastTested);
                return;
            }
            lastTested = number;

            if (HashCalculator.validate(number, data, zeros)) {
                // El número encontrado también cuenta como probado.
                publishRemainder(sincePublish + 1, lastTested);
                if (stop.compareAndSet(1, 0)) {
                    // Solo el ganador de la arbitración avisa de la solución.
                    String message = Protocol.SOL + " " + number;
                    writer.send(message);
                    if (events != null) {
                        events.clientMessage(message);
                        events.solutionSent(number);
                    }
                }
                // Baja el contador después de arbitrar, nunca antes.
                pending.decrementAndGet();
                return;
            }

            sincePublish++;
            if (sincePublish >= Protocol.PROGRESS_EVERY) {
                publishRemainder(sincePublish, lastTested);
                sincePublish = 0;
            }
        }

        publishRemainder(sincePublish, lastTested);

        // Solo el último que agota su trozo avisa de que no hay solución, y solo
        // si la bandera sigue a 1 (nadie encontró nada y nadie paró la ronda).
        if (pending.decrementAndGet() == 0 && stop.get() == 1) {
            writer.send(Protocol.NOSOL);
            if (events != null) {
                events.clientMessage(Protocol.NOSOL);
            }
        }
    }

    // Suma los números probados que faltaban y apunta el último que se probó.
    private void publishRemainder(int count, int lastTested) {
        if (count > 0) {
            checked.addAndGet(count);
            lastNumber.set(lastTested);
        }
    }
}
