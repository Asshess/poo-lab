package ve.ucab.crystalheist.server.spike;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.net.ProtocolException;

/**
 * Prueba de integración del relay con sockets reales (sin gráficos,
 * requisito de la sección de tests de AGENTS.md).
 */
class SpikeRelayTest {

    /** Conexión de cliente al relay: socket + streams binarios. */
    private record Conn(Socket socket, DataInputStream in, DataOutputStream out)
            implements AutoCloseable {

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }

    private Conn conectar(int port) throws IOException {
        Socket socket = new Socket("127.0.0.1", port);
        socket.setTcpNoDelay(true);
        return new Conn(socket,
                new DataInputStream(socket.getInputStream()),
                new DataOutputStream(socket.getOutputStream()));
    }

    @Test
    void reenviaCadaMensajeSoloALosDemasClientes() throws Exception {
        try (SpikeRelay relay = new SpikeRelay(0)) {
            relay.start();
            try (Conn a = conectar(relay.port());
                    Conn b = conectar(relay.port());
                    Conn c = conectar(relay.port())) {
                assertTrue(relay.awaitClients(3, Duration.ofSeconds(5)),
                        "el relay no vio a los 3 clientes a tiempo");

                SpikeProtocol.writeFrame(a.out, "hola de A");
                assertEquals("hola de A", SpikeProtocol.readFrame(b.in));
                assertEquals("hola de A", SpikeProtocol.readFrame(c.in));

                SpikeProtocol.writeFrame(c.out, "hola de C");
                assertEquals("hola de C", SpikeProtocol.readFrame(a.in));
                assertEquals("hola de C", SpikeProtocol.readFrame(b.in));
            }
        }
    }

    @Test
    void clienteDesconectadoNoRecibeNiEnviaMas() throws Exception {
        try (SpikeRelay relay = new SpikeRelay(0)) {
            relay.start();
            Conn a = conectar(relay.port());
            Conn b = conectar(relay.port());
            assertTrue(relay.awaitClients(2, Duration.ofSeconds(5)));

            b.close();
            // b cerró su socket: el relay lo debe detectar al intentar escribirle.
            SpikeProtocol.writeFrame(a.out, "ping para b");
            SpikeProtocol.writeFrame(a.out, "ping 2");

            // a sigue vivo: recibe su propio eco de nadie, pero b ya no recibe.
            // (No hay terceros; comprobamos que el relay no explote y siga corriendo.)
            assertTrue(relay.awaitClients(1, Duration.ofSeconds(5)),
                    "el relay no registró la desconexión de b");
            a.close();
        }
    }

    /**
     * Regla del historial: un cliente que se conecta tarde recibe los
     * mensajes previos (reenvío) y sigue recibiendo los que se envíen en
     * vivo. Sin el reenvío, el último en conectarse perdería los saludos
     * del issue 5.
     */
    @Test
    void unClienteTardioRecibeElHistorialYLosMensajesEnVivo() throws Exception {
        try (SpikeRelay relay = new SpikeRelay(0)) {
            relay.start();
            try (Conn a = conectar(relay.port())) {
                assertTrue(relay.awaitClients(1, Duration.ofSeconds(5)));
                SpikeProtocol.writeFrame(a.out, "hola temprano");

                // b llega después: el relay le debe reenviar el historial...
                try (Conn b = conectar(relay.port())) {
                    assertEquals("hola temprano", SpikeProtocol.readFrame(b.in));
                    // ...y seguirle enviando los mensajes en vivo.
                    SpikeProtocol.writeFrame(a.out, "hola en vivo");
                    assertEquals("hola en vivo", SpikeProtocol.readFrame(b.in));
                }
            }
        }
    }

    @Test
    void mensajeSobreLos64KBLanzaProtocolException() {
        DataOutputStream out = new DataOutputStream(new ByteArrayOutputStream());
        assertThrows(ProtocolException.class,
                () -> SpikeProtocol.writeFrame(out, "x".repeat(SpikeProtocol.MAX_MESSAGE_BYTES + 1)));
    }

    @Test
    void longitudNegativaAlLeerLanzaProtocolException() throws Exception {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        new DataOutputStream(buf).writeInt(-5); // 4 bytes big-endian: 0xFFFFFFFF
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(buf.toByteArray()));
        assertThrows(ProtocolException.class, () -> SpikeProtocol.readFrame(in));
    }

    @Test
    void flujoterminaOrdenadamenteDevuelveNull() throws Exception {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(new byte[0]));
        assertEquals(null, SpikeProtocol.readFrame(in));
    }
}
