package ve.ucab.crystalheist.client;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.function.IntSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Rescriptor de descubrimiento LAN (doc {@code 13-modo-lan-y-online.md} §4.4;
 * F4 fase 4): escucha el puerto UDP {@value LanDiscovery#PORT} y responde a cada
 * {@code CRYSTALHEIST|DISCOVER|1} con un {@code OFFER} que anuncia el nombre del
 * anfitrión, el puerto TCP de juego y los jugadores actuales.
 *
 * <p>Corre en el <b>proceso del cliente</b> en modo «Alojar partida»:
 * {@link EmbeddedServer} arranca el {@code GameServer} in-process y, junto a él,
 * este rescriptor, de modo que otros clientes de la LAN descubren la partida
 * con {@link LanDiscovery#scan()}. El servidor standalone del VPS (online) no
 * usa descubrimiento: los clientes conectan a una dirección conocida.</p>
 *
 * <p>Es un {@link Runnable} con ciclo de vida propio: {@link #start()} lanza un
 * hilo daemon que llama a {@link #run()}; {@link #close()} (idempotente) detiene
 * el bucle y cierra el socket. Un paquete UDP raro de la red no tumba el
 * rescriptor: se loguea y se sigue (doc 13 §4.4).</p>
 */
public final class LanResponder implements Runnable, AutoCloseable {

    private static final Logger LOG = Logger.getLogger(LanResponder.class.getName());

    /** Máximo de jugadores que se anuncia (casa con {@code Room.SLOTS}). */
    static final int MAX_PLAYERS = 3;

    private final DatagramSocket socket;
    private final String hostName;
    private final int tcpPort;
    private final IntSupplier players;
    private final int maxPlayers;
    private volatile boolean running = true;
    private Thread thread;

    /**
     * Rescriptor en el puerto UDP por defecto ({@value LanDiscovery#PORT}).
     *
     * @param hostName nombre del anfitrión que se anuncia
     * @param tcpPort  puerto TCP de juego que se anuncia
     * @param players  supplier con los jugadores actuales de la sala
     * @throws SocketException si el puerto UDP ya está en uso
     */
    public LanResponder(String hostName, int tcpPort, IntSupplier players)
            throws SocketException {
        this(hostName, tcpPort, players, MAX_PLAYERS, LanDiscovery.PORT);
    }

    /**
     * Rescriptor con puerto UDP y máximo inyectables (los tests usan un puerto
     * libre para no pelearse con el 5556; producción usa {@value
     * LanDiscovery#PORT}).
     */
    LanResponder(String hostName, int tcpPort, IntSupplier players, int maxPlayers, int udpPort)
            throws SocketException {
        if (hostName == null) {
            throw new NullPointerException("hostName no puede ser null");
        }
        if (players == null) {
            throw new NullPointerException("players no puede ser null");
        }
        this.hostName = hostName;
        this.tcpPort = tcpPort;
        this.players = players;
        this.maxPlayers = maxPlayers;
        this.socket = new DatagramSocket(null);
        this.socket.setReuseAddress(true);
        this.socket.bind(new InetSocketAddress(udpPort));
    }

    /** Lanza el hilo daemon que escucha (idempotente). */
    public synchronized void start() {
        if (thread != null) {
            return;
        }
        thread = new Thread(this, "lan-responder");
        thread.setDaemon(true);
        thread.start();
    }

    /** El puerto UDP local (los tests lo leen para saber a dónde enviar). */
    public int localPort() {
        return socket.getLocalPort();
    }

    /**
     * Bucle del hilo daemon: recibe datagramas UDP y responde a cada
     * {@code DISCOVER} válido con su {@code OFFER} (nombre del host, puerto TCP
     * y jugadores). Un paquete raro o un {@code close()} no tumbran el
     * rescriptor: se loguean y se sigue escuchando.
     */
    @Override
    public void run() {
        byte[] buf = new byte[256];
        while (running) {
            try {
                DatagramPacket packet = new DatagramPacket(buf, buf.length);
                socket.receive(packet);
                String msg = new String(packet.getData(), 0, packet.getLength(),
                        StandardCharsets.UTF_8);
                if (isDiscover(msg)) {
                    byte[] reply = ServerOffer.buildOffer(hostName, tcpPort,
                            players.getAsInt(), maxPlayers).getBytes(StandardCharsets.UTF_8);
                    socket.send(new DatagramPacket(reply, reply.length,
                            packet.getAddress(), packet.getPort()));
                }
            } catch (IOException e) {
                // Un paquete raro o un close() no deben tumbar el rescriptor.
                if (running) {
                    LOG.log(Level.WARNING, "lan-responder: fallo sirviendo OFFER", e);
                }
            }
        }
    }

    /**
     * {@code true} si el mensaje es un {@code DISCOVER} de esta versión: se
     * validan los campos (no solo el prefijo) para no responder a basura de la
     * red ni a versiones distintas.
     */
    private static boolean isDiscover(String msg) {
        String[] parts = msg.split("\\|", -1);
        return parts.length >= 3
                && LanDiscovery.PREFIX.equals(parts[0])
                && "DISCOVER".equals(parts[1])
                && String.valueOf(LanDiscovery.VERSION).equals(parts[2]);
    }

    /** Detiene el bucle y cierra el socket (idempotente). */
    @Override
    public synchronized void close() {
        if (!running) {
            return;
        }
        running = false;
        socket.close();
        if (thread != null) {
            thread.interrupt();
        }
    }
}