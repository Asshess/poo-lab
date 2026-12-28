package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Random;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.net.HelloAccepted;
import ve.ucab.crystalheist.net.HeroState;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.Ping;
import ve.ucab.crystalheist.net.Pong;
import ve.ucab.crystalheist.net.ProtocolException;
import ve.ucab.crystalheist.net.Snapshot;

/**
 * Tests de {@link LaggySocket} (fase 5, tarea 2.9): latencia ida y vuelta
 * de ~200 ms, pérdida de snapshots del 5 % (y del 100 % con semilla
 * forzada) sin afectar al resto de mensajes, y validación de parámetros.
 */
class LaggySocketTest {

    /** Canal falso que responde Pong a cada Ping y admite mensajes a leer. */
    private static final class EchoConnection implements NetConnection {

        private final BlockingQueue<Message> toRead = new LinkedBlockingQueue<>();
        private volatile boolean closed;

        void enqueue(Message message) {
            toRead.add(message);
        }

        @Override
        public Message read() throws IOException, ProtocolException {
            while (true) {
                try {
                    Message message = toRead.poll(20, TimeUnit.MILLISECONDS);
                    if (message != null) {
                        return message; // se entrega lo encolado aunque ya esté cerrado
                    }
                    if (closed) {
                        return null;
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            }
        }

        @Override
        public void write(Message message) {
            if (message instanceof Ping ping) {
                toRead.add(new Pong(ping.timestamp()));
            }
        }

        @Override
        public void close() {
            closed = true;
        }
    }

    private static Snapshot snapshot(long tick) {
        return new Snapshot(tick,
                List.of(new Snapshot.SnapshotHero(1, (short) 10, (short) 20, (short) 100,
                        true, HeroState.ACTIVE, HeroClass.SHOOTER, 0, 0, 0)),
                List.of(),
                List.of());
    }

    /**
     * Ida y vuelta de un Ping→Pong: con rtt = 200 ms cada dirección espera
     * 100 ms, así que el Pong no puede llegar antes de ~150 ms ni tardar
     * una eternidad.
     */
    @Test
    void elPingPongTardaLoQueIndicaElRtt() throws Exception {
        EchoConnection echo = new EchoConnection();
        try (LaggySocket canal = new LaggySocket(echo, 200, 0.0, new Random(1L))) {
            long inicio = System.nanoTime();
            canal.write(new Ping(42L));
            Message respuesta = canal.read();
            long transcurrido = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - inicio);
            assertEquals(new Pong(42L), respuesta);
            assertTrue(transcurrido >= 150,
                    "con RTT 200 ms el Pong debe tardar al menos 150 ms (midió "
                            + transcurrido + " ms)");
            assertTrue(transcurrido < 1200,
                    "el retardo no debe dispararse (midió " + transcurrido + " ms)");
        }
    }

    /** Con pérdida 0 se entregan todos los mensajes en orden y termina en EOF. */
    @Test
    void sinPerdidaEntregaTodoEnOrdenYTerminaLimpio() throws Exception {
        EchoConnection eco = new EchoConnection();
        eco.enqueue(new HelloAccepted(7, false));
        eco.enqueue(snapshot(1));
        eco.enqueue(snapshot(2));
        eco.close();
        try (LaggySocket canal = new LaggySocket(eco, 0, 0.0, new Random(1L))) {
            assertEquals(new HelloAccepted(7, false), canal.read());
            assertEquals(snapshot(1), canal.read());
            assertEquals(snapshot(2), canal.read());
            assertNull(canal.read(), "tras cerrar el canal real, EOF limpio");
            assertEquals(0, canal.droppedSnapshots());
        }
    }

    /**
     * Con pérdida 1.0 todos los snapshots se descartan, pero los mensajes
     * de control (HelloAccepted, Pong) pasan intactos: el héroe no se
     * congela para siempre porque el siguiente snapshot que sí llega da la
     * posición absoluta (doc 04 §4).
     */
    @Test
    void losSnapshotsSePierdenPeroLosMensajesDeControlPasan() throws Exception {
        EchoConnection eco = new EchoConnection();
        eco.enqueue(snapshot(1));
        eco.enqueue(new HelloAccepted(3, false));
        eco.enqueue(snapshot(2));
        eco.enqueue(new Pong(9L));
        eco.close();
        try (LaggySocket canal = new LaggySocket(eco, 0, 1.0, new Random(1L))) {
            assertEquals(new HelloAccepted(3, false), canal.read());
            assertEquals(new Pong(9L), canal.read());
            assertNull(canal.read());
            assertEquals(2, canal.droppedSnapshots(), "los dos snapshots se descartaron");
        }
    }

    /** Con pérdida 0.05 y semilla fija se pierde aproximadamente el 5 % (batería de 400). */
    @Test
    void laPerdidaPorDefectoCaeCercaDelCincoPorCiento() throws Exception {
        EchoConnection eco = new EchoConnection();
        for (int i = 0; i < 400; i++) {
            eco.enqueue(snapshot(i));
        }
        eco.close();
        int recibidos = 0;
        try (LaggySocket canal = new LaggySocket(eco, 0,
                LaggySocket.DEFAULT_SNAPSHOT_LOSS, new Random(12345L))) {
            while (canal.read() != null) {
                recibidos++;
            }
            int perdidos = canal.droppedSnapshots();
            assertEquals(400, recibidos + perdidos, "cada snapshot se entrega o se pierde");
            assertTrue(perdidos > 5 && perdidos < 45,
                    "con 400 snapshots al 5 % deben perderse entre 6 y 44 (fueron "
                            + perdidos + ")");
        }
    }

    @Test
    void parametrosInvalidosSeRechazan() {
        EchoConnection eco = new EchoConnection();
        assertThrows(NullPointerException.class,
                () -> new LaggySocket(null, 200, 0.05, new Random(1L)));
        assertThrows(IllegalArgumentException.class,
                () -> new LaggySocket(eco, -1, 0.05, new Random(1L)));
        assertThrows(IllegalArgumentException.class,
                () -> new LaggySocket(eco, 200, -0.1, new Random(1L)));
        assertThrows(IllegalArgumentException.class,
                () -> new LaggySocket(eco, 200, 1.1, new Random(1L)));
        assertThrows(NullPointerException.class,
                () -> new LaggySocket(eco, 200, 0.05, null));
    }

    /** Tras cerrar, escribir lanza IOException y leer devuelve null. */
    @Test
    void cerrarBloqueaEscrituraYDevuelveFinDeLectura() throws Exception {
        EchoConnection eco = new EchoConnection();
        LaggySocket canal = new LaggySocket(eco, 0, 0.0, new Random(1L));
        canal.close();
        canal.close(); // idempotente
        assertNull(canal.read());
        assertThrows(IOException.class, () -> canal.write(new Ping(1L)));
    }
}
