import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

// El equipo de mineros del cliente: reparte el rango, arranca los hilos y espera a todos.
public final class MinerGroup {

    private final List<Miner> miners = new ArrayList<>();
    private final AtomicInteger stop = new AtomicInteger(1);
    private final AtomicInteger pending;

    public MinerGroup(int from, int to, String data, int zeros, SocketWriter writer, int threads) {
        int[][] ranges = split(from, to, threads);
        // El contador de pendientes lleva el número real de sub-rangos: si el rango
        // es más pequeño que N hay menos hilos, y el último tiene que verlo a 0.
        pending = new AtomicInteger(ranges.length);
        for (int[] range : ranges) {
            miners.add(new Miner(range[0], range[1], data, zeros, writer, stop, pending));
        }
    }

    // Arranca los N hilos.
    public void start() {
        for (Miner miner : miners) {
            miner.start();
        }
    }

    // Pone la bandera a 0: los hilos dejan de buscar.
    public void stop() {
        stop.set(0);
    }

    // Espera a que terminen todos los hilos del grupo.
    public void joinAll() throws InterruptedException {
        for (Miner miner : miners) {
            miner.join();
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
}
