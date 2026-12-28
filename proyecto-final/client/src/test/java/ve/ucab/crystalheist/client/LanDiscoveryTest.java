package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests de descubrimiento LAN en loopback (F4 fase 4, doc 13 §4.4): el ciclo
 * completo cliente ({@link LanDiscovery#scanOn}) → rescriptor ({@link
 * LanResponder}) → cliente, y la robustez del rescriptor ante un paquete que no
 * es un DISCOVER. Se usa un puerto efímero (0) para no pelearse con el 5556
 * real; el broadcast de {@code scan()} y la prueba LAN entre dos laptops los
 * hace el usuario (doc 13 §4.5: el aislamiento de clientes lo rompe).
 */
class LanDiscoveryTest {

    private static final InetAddress LOOPBACK;

    static {
        try {
            LOOPBACK = InetAddress.getByName("127.0.0.1");
        } catch (Exception e) {
            throw new AssertionError("loopback siempre resuelve", e);
        }
    }

    @Test
    void elRescriptorRespondeUnDiscoverConSuOffer() throws Exception {
        try (LanResponder responder = new LanResponder("Ana", 5555, () -> 1, 3, 0)) {
            responder.start();
            List<ServerOffer> found =
                    LanDiscovery.scanOn(LOOPBACK, responder.localPort(), 800);
            assertEquals(1, found.size(), "el DISCOVER recibe un OFFER");
            ServerOffer offer = found.get(0);
            assertEquals("Ana", offer.hostName());
            assertEquals(5555, offer.tcpPort());
            assertEquals(1, offer.players());
            assertEquals(3, offer.maxPlayers());
            assertEquals(LOOPBACK, offer.address(), "la IP de conexión es la del paquete");
        }
    }

    @Test
    void elRescriptorSobreviveUnPaqueteQueNoEsDiscover() throws Exception {
        try (LanResponder responder = new LanResponder("Ana", 5555, () -> 2, 3, 0)) {
            responder.start();
            // Basura de red (no es DISCOVER): el rescriptor la ignora y sigue vivo.
            try (DatagramSocket emitter = new DatagramSocket()) {
                byte[] basura = "HOLA|QUE|TAL".getBytes(StandardCharsets.UTF_8);
                emitter.send(new DatagramPacket(basura, basura.length,
                        LOOPBACK, responder.localPort()));
            }
            // Un DISCOVER posterior aún recibe respuesta (el rescriptor no cayó).
            List<ServerOffer> found =
                    LanDiscovery.scanOn(LOOPBACK, responder.localPort(), 800);
            assertEquals(1, found.size(), "el rescriptor ignoró la basura y siguió sirviendo");
            assertEquals(2, found.get(0).players());
        }
    }
}