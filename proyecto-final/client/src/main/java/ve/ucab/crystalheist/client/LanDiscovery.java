package ve.ucab.crystalheist.client;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.nio.charset.StandardCharsets;

/**
 * Descubrimiento automático de partidas en la LAN por UDP (doc
 * {@code 13-modo-lan-y-online.md} §4.4; F4 fase 4). El cliente hace broadcast
 * de un {@code DISCOVER} al puerto UDP {@value #PORT} y recoge los {@code
 * OFFER} que respondan los anfitriones ( {@link LanResponder}, que corre en el
 * proceso del cliente en modo «Alojar partida»).
 *
 * <p>Protocolo de texto plano, campos separados por {@code |} (no usa la
 * jerarquía {@code Message} del TCP):</p>
 *
 * <pre>CRYSTALHEIST|DISCOVER|1                 cliente → broadcast :5556
 * CRYSTALHEIST|OFFER|1|Ana|5555|1|3      anfitrión → quien preguntó</pre>
 *
 * <p>El descubrimiento usa el puerto UDP {@value #PORT}; el juego el TCP
 * 5555: dos reglas de firewall distintas. <b>Siempre existe la ruta manual</b>
 * (escribir IP y puerto en {@link ConnectView}): el broadcast no funciona en
 * redes con aislamiento de clientes (doc 13 §4.5), así que el descubrimiento
 * es comodidad, no el único camino. La prueba LAN real entre dos laptops la
 * hace el usuario; aquí se verifica en loopback y con tests de protocolo.</p>
 *
 * <p>La duración del scan ({@link System#currentTimeMillis()}) es temporización
 * de E/S de red, no un reloj de simulación: la simulación no lo conoce (mismo
 * criterio que los relojes de presentación de F3/F4).</p>
 */
public final class LanDiscovery {

    /** Puerto UDP de descubrimiento (doc 13 §4.4); el juego usa el TCP 5555. */
    public static final int PORT = 5556;

    /** Versión del protocolo de descubrimiento (casa con los OFFER/DISCOVER). */
    public static final int VERSION = 1;

    /** Prefijo mágico de todos los mensajes de descubrimiento. */
    public static final String PREFIX = "CRYSTALHEIST";

    /** Duración por defecto del broadcast (doc 13 §4.4: ~1.5 s). */
    public static final long SCAN_MILLIS = 1500;

    private LanDiscovery() {
    }

    /**
     * Mensaje {@code DISCOVER} que el cliente hace broadcast (doc 13 §4.4).
     *
     * @return {@code CRYSTALHEIST|DISCOVER|<versión>}
     */
    public static String discoverMessage() {
        return PREFIX + "|DISCOVER|" + VERSION;
    }

    /**
     * Busca partidas en la LAN: broadcast del {@code DISCOVER} al puerto
     * {@value #PORT} (a {@code 255.255.255.255} y al broadcast de cada interfaz
     * activa) y escucha {@code OFFER} durante {@value #SCAN_MILLIS} ms.
     * Elimina duplicados (la misma partida puede responder por varias
     * interfaces). No lanza por un paquete raro de la red: los ignora.
     *
     * @return las partidas descubiertas (puede ser vacía; nunca {@code null})
     * @throws IOException si no se puede abrir el socket o la lista de interfaces
     */
    public static List<ServerOffer> scan() throws IOException {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setBroadcast(true);
            socket.setSoTimeout(300);
            byte[] req = discoverMessage().getBytes(StandardCharsets.UTF_8);
            // 255.255.255.255 solo sale por la interfaz por defecto: se envía
            // también al broadcast de cada interfaz activa (doc 13 §4.4).
            sendTo(socket, req, InetAddress.getByName("255.255.255.255"), PORT);
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) {
                    continue;
                }
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    if (ia.getBroadcast() != null) {
                        sendTo(socket, req, ia.getBroadcast(), PORT);
                    }
                }
            }
            return collectOffers(socket, SCAN_MILLIS);
        }
    }

    /**
     * Costura testeable: envía el {@code DISCOVER} directamente a
     * {@code target:port} (en vez de hacer broadcast) y recoge los OFFER. Permite
     * verificar el ciclo completo cliente→servidor→cliente en loopback sin
     * depender de la semántica de broadcast (flaca en contenedores/CI).
     *
     * @param target         dirección a la que enviar el DISCOVER
     * @param port           puerto UDP del rescriptor
     * @param listenMillis   cuánto tiempo escuchar respuestas
     * @return las partidas descubiertas (puede ser vacía; nunca {@code null})
     * @throws IOException si no se puede abrir el socket o enviar
     */
    static List<ServerOffer> scanOn(InetAddress target, int port, long listenMillis)
            throws IOException {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(200);
            byte[] req = discoverMessage().getBytes(StandardCharsets.UTF_8);
            sendTo(socket, req, target, port);
            return collectOffers(socket, listenMillis);
        }
    }

    /** Bucle de escucha: parsea los OFFER y elimina duplicados por partida. */
    private static List<ServerOffer> collectOffers(DatagramSocket socket, long listenMillis)
            throws IOException {
        List<ServerOffer> found = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        byte[] buf = new byte[256];
        long end = System.currentTimeMillis() + listenMillis;
        while (System.currentTimeMillis() < end) {
            try {
                DatagramPacket packet = new DatagramPacket(buf, buf.length);
                socket.receive(packet);
                String msg = new String(packet.getData(), 0, packet.getLength(),
                        StandardCharsets.UTF_8);
                ServerOffer.parse(msg, packet.getAddress()).ifPresent(offer -> {
                    // La misma partida puede responder por varias interfaces:
                    // se deduplica por identidad (nombre + puerto TCP), no por IP.
                    String key = offer.hostName() + ":" + offer.tcpPort();
                    if (seen.add(key)) {
                        found.add(offer);
                    }
                });
            } catch (SocketTimeoutException ignored) {
                // Sin respuesta en este fragmento: se sigue hasta el final.
            }
        }
        return found;
    }

    private static void sendTo(DatagramSocket socket, byte[] data, InetAddress address, int port)
            throws IOException {
        socket.send(new DatagramPacket(data, data.length, address, port));
    }
}