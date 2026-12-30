package ve.ucab.crystalheist.client;

import java.net.InetAddress;
import java.util.List;

/**
 * Check vivo de descubrimiento LAN en loopback (F4 fase 4, doc 13 §4.4).
 *
 * <p>Usa las clases REALES del cliente ({@link LanResponder} y
 * {@link LanDiscovery}) — no una reimplementación — para cerrar el ciclo
 * completo DISCOVER → OFFER → parse en loopback. El rescriptor se ata a un
 * puerto UDP efímero (0) para no pelearse con el 5556 real; el broadcast de
 * {@code scan()} y la prueba LAN entre dos laptops los hace el usuario
 * (doc 13 §4.5: el aislamiento de clientes lo rompe).</p>
 *
 * <p>Se compila contra {@code client.jar} (las tres clases son Java puro, sin
 * libGDX) y se ejecuta con el jar + este directorio en el classpath. Imprime
 * una línea {@code LAN_LOOPBACK=OK …} o {@code LAN_LOOPBACK=FAIL} y sale con
 * código 0/1.</p>
 */
public final class LanLoopback {

    private LanLoopback() {
    }

    public static void main(String[] args) throws Exception {
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        try (LanResponder responder = new LanResponder("Ana", 5555, () -> 1, 3, 0)) {
            responder.start();
            List<ServerOffer> found =
                    LanDiscovery.scanOn(loopback, responder.localPort(), 1500);
            if (found.isEmpty()) {
                System.out.println("LAN_LOOPBACK=FAIL");
                System.exit(1);
            }
            ServerOffer offer = found.get(0);
            System.out.println("LAN_LOOPBACK=OK host=" + offer.hostName()
                    + " tcpPort=" + offer.tcpPort()
                    + " players=" + offer.players() + "/" + offer.maxPlayers()
                    + " addr=" + offer.address().getHostAddress());
        }
    }
}