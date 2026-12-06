import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

// El equipo de mineros del cliente: reparte el rango, arranca los hilos y espera a todos.
public final class MinerGroup {

    private final List<Miner> miners = new ArrayList<>();
    private final AtomicInteger stop = new AtomicInteger(1);
    private final AtomicInteger pending;
    private final AtomicInteger checked;
    private final AtomicInteger lastNumber;
    private final int total;
    private final ClientEvents events;
    private Thread sampler;

    public MinerGroup(int from, int to, String data, int zeros, SocketWriter writer,
                      int threads, ClientEvents events) {
        this.events = events;
        this.total = to - from + 1;
        this.checked = new AtomicInteger(0);
        this.lastNumber = new AtomicInteger(from);

        int[][] ranges = split(from, to, threads);
        // El contador de pendientes lleva el número real de sub-rangos: si el rango
        // es más pequeño que N hay menos hilos, y el último tiene que verlo a 0.
        pending = new AtomicInteger(ranges.length);
        for (int[] range : ranges) {
            miners.add(new Miner(range[0], range[1], data, zeros, writer, stop, pending,
                    events, checked, lastNumber));
        }
    }

    // Constructor sin observador, para las pruebas que no necesitan avisos.
    public MinerGroup(int from, int to, String data, int zeros, SocketWriter writer, int threads) {
        this(from, to, data, zeros, writer, threads, null);
    }

    // Arranca los N hilos y, si hay observador, el hilo que muestrea el avance.
    public void start() {
        for (Miner miner : miners) {
            miner.start();
        }
        if (events != null) {
            sampler = new Thread(new Runnable() {
                @Override
                public void run() {
                    sampleProgress();
                }
            });
            sampler.start();
        }
    }

    // Pone la bandera a 0: los hilos dejan de buscar.
    public void stop() {
        stop.set(0);
    }

    // Espera a que terminen todos los hilos del grupo y el muestreador.
    public void joinAll() throws InterruptedException {
        if (sampler != null) {
            sampler.interrupt();
        }
        for (Miner miner : miners) {
            miner.join();
        }
        if (sampler != null) {
            sampler.join();
        }
    }

    // Cuántos hilos tiene el grupo.
    public int size() {
        return miners.size();
    }

    // Cuántos hilos del grupo siguen vivos.
    public int aliveCount() {
        int alive = 0;
        for (Miner miner : miners) {
            if (miner.isAlive()) {
                alive++;
            }
        }
        return alive;
    }

    // Números probados en la ronda.
    public int getChecked() {
        return checked.get();
    }

    // Números que tiene el rango de la ronda.
    public int getTotal() {
        return total;
    }

    // Último número que se publicó como probado.
    public int getLastNumber() {
        return lastNumber.get();
    }

    // Reparte el rango [desde, hasta] en bloques consecutivos casi iguales: los
    // sobrantes van a los primeros hilos. Devuelve un array de {inicio, fin}.
    public static int[][] split(int from, int to, int threads) {
        int total = to - from + 1;
        int n = Math.min(threads, total);
        int base = total / n;
        int rest = total % n;
        int[][] ranges = new int[n][2];
        int start = from;
        for (int i = 0; i < n; i++) {
            int length = base + (i < rest ? 1 : 0);
            ranges[i][0] = start;
            ranges[i][1] = start + length - 1;
            start = ranges[i][1] + 1;
        }
        return ranges;
    }

    // Muestrea el avance cada 200 ms. Comprueba la parada y el final en cada vuelta.
    private void sampleProgress() {
        while (true) {
            try {
                Thread.sleep(Protocol.PROGRESS_SAMPLE_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }

            boolean finished = stop.get() == 0 || checked.get() >= total;
            events.progress(checked.get(), total, lastNumber.get());
            if (finished) {
                return;
            }
        }
    }
}
