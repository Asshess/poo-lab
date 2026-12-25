package ve.ucab.crystalheist.client;

import java.io.IOException;
import java.net.SocketException;
import java.util.Random;
import java.util.concurrent.DelayQueue;
import java.util.concurrent.Delayed;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.ProtocolException;
import ve.ucab.crystalheist.net.Snapshot;

/**
 * Decorador de {@link NetConnection} que simula latencia y pérdida de
 * snapshots (plan 04 §8; {@code docs/PROMPT-F2.md}, tarea 2.9): cada
 * mensaje se entrega media ida ({@code rttMillis / 2}) después en cada
 * dirección —ida y vuelta = {@code rttMillis}— y una fracción de los
 * {@link Snapshot} recibidos se descarta (5 % por defecto).
 *
 * <p>No bloquea a quien escribe: {@link #write} encola y un hilo propio
 * entrega cuando toca; la lectura la alimenta otro hilo que lee el canal
 * real y publica con retraso, así un snapshot perdido no detiene a los
 * siguientes. La aleatoriedad es un {@link Random} inyectado
 * (determinista con semilla, regla 4 de {@code AGENTS.md}).</p>
 */
public final class LaggySocket implements NetConnection {

    private static final Logger LOG = Logger.getLogger(LaggySocket.class.getName());

    /** Latencia ida y vuelta por defecto del flag {@code --lag} (plan 04 §8). */
    public static final long DEFAULT_RTT_MILLIS = 200;

    /** Pérdida de snapshots por defecto (plan 04 §8: 5 %). */
    public static final double DEFAULT_SNAPSHOT_LOSS = 0.05;

    private static final long POLL_MILLIS = 100;

    private final NetConnection delegate;
    private final long oneWayNanos;
    private final double snapshotLoss;
    private final Random random;
    private final DelayQueue<Outgoing> incoming = new DelayQueue<>();
    private final DelayQueue<Outgoing> outgoing = new DelayQueue<>();
    private final AtomicInteger droppedSnapshots = new AtomicInteger();
    private final Thread readerThread;
    private final Thread writerThread;
    private volatile boolean closed;
    private volatile IOException readFailure;
    private volatile IOException writeFailure;
    private volatile boolean readEof;

    /**
     * @param delegate canal real que se decora
     * @param rttMillis latencia simulada de ida y vuelta en ms (>= 0)
     * @param snapshotLoss probabilidad de descartar un snapshot (0.0 a 1.0)
     * @param random fuente de aleatoriedad con semilla inyectada
     */
    public LaggySocket(NetConnection delegate, long rttMillis, double snapshotLoss,
            Random random) {
        if (delegate == null) {
            throw new NullPointerException("delegate no puede ser null");
        }
        if (rttMillis < 0) {
            throw new IllegalArgumentException("rttMillis no puede ser negativo: " + rttMillis);
        }
        if (snapshotLoss < 0.0 || snapshotLoss > 1.0) {
            throw new IllegalArgumentException("snapshotLoss debe estar entre 0 y 1: " + snapshotLoss);
        }
        if (random == null) {
            throw new NullPointerException("random no puede ser null");
        }
        this.delegate = delegate;
        this.oneWayNanos = TimeUnit.MILLISECONDS.toNanos(rttMillis) / 2;
        this.snapshotLoss = snapshotLoss;
        this.random = random;
        this.readerThread = new Thread(this::pumpReads, "laggy-reader");
        this.writerThread = new Thread(this::pumpWrites, "laggy-writer");
        this.readerThread.setDaemon(true);
        this.writerThread.setDaemon(true);
        this.readerThread.start();
        this.writerThread.start();
    }

    /**
     * Envuelve un canal con la latencia y pérdida por defecto del plan 04 §8.
     *
     * @param delegate canal real que se decora
     * @param rttMillis latencia simulada de ida y vuelta en ms
     * @param random fuente de aleatoriedad con semilla inyectada
     * @return el canal decorado
     */
    public static LaggySocket wrap(NetConnection delegate, long rttMillis, Random random) {
        return new LaggySocket(delegate, rttMillis, DEFAULT_SNAPSHOT_LOSS, random);
    }

    private void pumpReads() {
        try {
            while (!closed) {
                Message message = delegate.read();
                if (message == null) {
                    readEof = true;
                    return;
                }
                if (message instanceof Snapshot && shouldDropSnapshot()) {
                    droppedSnapshots.incrementAndGet();
                    LOG.fine("LaggySocket: snapshot descartado (pérdida simulada)");
                    continue;
                }
                incoming.add(new Outgoing(message, System.nanoTime() + oneWayNanos));
            }
        } catch (IOException e) {
            readFailure = e;
        } catch (ProtocolException e) {
            readFailure = new IOException("error de protocolo: " + e.getMessage(), e);
        }
    }

    private boolean shouldDropSnapshot() {
        return snapshotLoss > 0.0 && random.nextDouble() < snapshotLoss;
    }

    private void pumpWrites() {
        try {
            while (!closed) {
                Outgoing item = outgoing.poll(POLL_MILLIS, TimeUnit.MILLISECONDS);
                if (item == null) {
                    continue;
                }
                delegate.write(item.message);
            }
        } catch (IOException e) {
            writeFailure = e;
            close();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public Message read() throws IOException, ProtocolException {
        while (true) {
            if (closed) {
                return null;
            }
            Outgoing item;
            try {
                item = incoming.poll(POLL_MILLIS, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
            if (item != null) {
                return item.message;
            }
            IOException failure = readFailure;
            if (failure != null) {
                throw failure;
            }
            if (readEof && incoming.isEmpty()) {
                return null;
            }
        }
    }

    @Override
    public void write(Message message) throws IOException {
        if (closed) {
            throw new SocketException("conexión cerrada");
        }
        IOException failure = writeFailure;
        if (failure != null) {
            throw new IOException("el canal cerró: " + failure.getMessage(), failure);
        }
        outgoing.add(new Outgoing(message, System.nanoTime() + oneWayNanos));
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        readerThread.interrupt();
        writerThread.interrupt();
        delegate.close();
    }

    /**
     * @return cuántos snapshots se descartaron por la pérdida simulada
     */
    int droppedSnapshots() {
        return droppedSnapshots.get();
    }

    /** Entrada de la cola con retraso: mensaje y momento en que se entrega. */
    private static final class Outgoing implements Delayed {

        private final Message message;
        private final long deliverAtNanos;

        Outgoing(Message message, long deliverAtNanos) {
            this.message = message;
            this.deliverAtNanos = deliverAtNanos;
        }

        @Override
        public long getDelay(TimeUnit unit) {
            return unit.convert(deliverAtNanos - System.nanoTime(), TimeUnit.NANOSECONDS);
        }

        @Override
        public int compareTo(Delayed other) {
            return Long.compare(this.deliverAtNanos, ((Outgoing) other).deliverAtNanos);
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Outgoing outgoing)) {
                return false;
            }
            return deliverAtNanos == outgoing.deliverAtNanos
                    && message.equals(outgoing.message);
        }

        @Override
        public int hashCode() {
            return 31 * Long.hashCode(deliverAtNanos) + message.hashCode();
        }
    }
}
