package ve.ucab.crystalheist.client;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;
import ve.ucab.crystalheist.server.GameServer;
import ve.ucab.crystalheist.server.ServerConfig;
import ve.ucab.crystalheist.util.SystemClock;

/**
 * Servidor embebido en el cliente (doc 13 §4.2; {@code docs/PROMPT-F2.md},
 * tarea 2.12): envuelve el mismo {@link GameServer} que corre en el VPS y lo
 * arranca en un hilo para el botón "Alojar partida" del menú.
 *
 * <p>El constructor del servidor es el de sala única ({@link
 * ServerConfig#lanConfig}, {@code maxRooms = 1}: el menú LAN no tiene menú de
 * salas, doc 15 §5) y escucha en todas las interfaces ({@code 0.0.0.0}); el
 * anfitrión se conecta por {@code localhost} como cualquier otro cliente.
 * {@link #close()} (llamado en el {@code dispose()} de libGDX) detiene el
 * servidor y avisa a los demás con {@code ErrorMsg(SERVIDOR_CERRADO)}.</p>
 */
public final class EmbeddedServer implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(EmbeddedServer.class.getName());

    /** Tope para que el hilo de arranque confirme el bind. */
    static final long START_TIMEOUT_MILLIS = 5000;

    private final GameServer server;
    private volatile boolean started;
    private final AtomicBoolean closed = new AtomicBoolean();
    private volatile Thread shutdownHook;

    /**
     * Servidor embebido con el puerto y la clave dados (configuración
     * estándar del enunciado).
     *
     * @param port puerto TCP de escucha (0 = elegir uno libre)
     * @param password clave exigida en el {@code Hello} (vacía = sin clave)
     */
    public EmbeddedServer(int port, String password) {
        this(new GameServer(ServerConfig.lanConfig(port, password), new SystemClock()));
    }

    /**
     * Servidor embebido sobre una instancia ya construida (los tests le
     * inyectan configuración corta y generador fijo).
     *
     * @param server servidor a envolver
     */
    EmbeddedServer(GameServer server) {
        if (server == null) {
            throw new NullPointerException("server no puede ser null");
        }
        this.server = server;
    }

    /**
     * Arranca el servidor en un hilo (el hilo de render no se bloquea en el
     * bind) y espera a que quede escuchando.
     *
     * @throws IOException si el puerto está ocupado (el menú muestra "Puerto
     *                     en uso") o si el servidor no arranca en el plazo
     */
    public void start() throws IOException {
        if (closed.get()) {
            throw new IllegalStateException("el servidor embebido ya fue cerrado");
        }
        if (started) {
            throw new IllegalStateException("el servidor embebido ya está escuchando");
        }
        AtomicReference<IOException> failure = new AtomicReference<>();
        Thread starter = new Thread(() -> {
            try {
                server.start();
            } catch (IOException e) {
                failure.set(e);
            }
        }, "embedded-server-start");
        starter.setDaemon(true);
        starter.start();
        try {
            starter.join(START_TIMEOUT_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            server.stop();
            throw new IOException("arranque del servidor interrumpido", e);
        }
        if (starter.isAlive()) {
            server.stop();
            throw new IOException("el servidor no arrancó en " + START_TIMEOUT_MILLIS + " ms");
        }
        IOException error = failure.get();
        if (error != null) {
            throw error;
        }
        started = true;
        // Si el proceso muere de golpe (kill, cerrar la ventana sin dispose),
        // los invitados igual reciben ErrorMsg(SERVIDOR_CERRADO).
        Thread hook = new Thread(this::close, "embedded-server-shutdown");
        try {
            Runtime.getRuntime().addShutdownHook(hook);
            shutdownHook = hook;
        } catch (IllegalStateException alreadyShuttingDown) {
            shutdownHook = null;
        }
        LOG.info(() -> "servidor embebido escuchando en el puerto " + server.port());
    }

    /** @return el puerto real de escucha. */
    public int port() {
        return server.port();
    }

    /** @return el código de la sala (la clave de 4 letras del lobby). */
    public String roomCode() {
        return server.roomCode();
    }

    /** @return cuántos jugadores hay conectados (el lobby muestra x/3). */
    public int playersConnected() {
        return server.playersConnected();
    }

    /** @return true si está escuchando. */
    public boolean isRunning() {
        return started && !closed.get();
    }

    /**
     * Detiene el servidor (idempotente): cierra el socket y avisa a los
     * clientes con {@code ErrorMsg(SERVIDOR_CERRADO)}.
     */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        started = false;
        Thread hook = shutdownHook;
        shutdownHook = null;
        if (hook != null) {
            try {
                Runtime.getRuntime().removeShutdownHook(hook);
            } catch (IllegalStateException shuttingDown) {
                // el cierre lo disparó el propio hook: nada que quitar
            }
        }
        server.stop();
    }

    /**
     * Direcciones IPv4 de red local de esta máquina, con el nombre del
     * adaptador, para que el anfitrión dicte la de su WiFi (doc 13 §4.3).
     * Se omiten los puentes virtuales de Docker/VMs (en una laptop suelen
     * llenar la lista y tapar la IP real) y las interfaces físicas van
     * primero (WiFi/Ethernet), después VPN/Zerotier/Tailscale.
     *
     * @return la lista ordenada de {@code "adaptador: ip"} (puede estar vacía)
     */
    public static List<String> localIpv4() {
        List<String> addresses = new ArrayList<>();
        try {
            for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nic.isUp() || nic.isLoopback() || isVirtualBridge(nic.getDisplayName())) {
                    continue;
                }
                for (InetAddress address : Collections.list(nic.getInetAddresses())) {
                    if (isLanIpv4(address)) {
                        addresses.add(nic.getDisplayName() + ": " + address.getHostAddress());
                    }
                }
            }
        } catch (SocketException e) {
            LOG.log(Level.FINE, () -> "no se pudieron listar las interfaces: " + e.getMessage());
        }
        addresses.sort(EmbeddedServer::compareAdapters);
        return addresses;
    }

    /**
     * Ordena las líneas {@code "adaptador: ip"}: primero las físicas
     * (WiFi/Ethernet), luego el resto, y a igualdad alfabético.
     */
    private static int compareAdapters(String a, String b) {
        boolean fa = isPhysicalAdapter(a);
        boolean fb = isPhysicalAdapter(b);
        if (fa != fb) {
            return fa ? -1 : 1;
        }
        return a.compareTo(b);
    }

    /** @param line línea {@code "adaptador: ip"}; mira solo el adaptador. */
    static boolean isPhysicalAdapter(String line) {
        String name = line.contains(":") ? line.substring(0, line.indexOf(':')) : line;
        String n = name.toLowerCase(Locale.ROOT);
        return n.startsWith("en") || n.startsWith("eth") || n.startsWith("wl")
                || n.startsWith("wi-fi") || n.startsWith("wifi");
    }

    /** @param name nombre del adaptador; true para puentes virtuales. */
    static boolean isVirtualBridge(String name) {
        if (name == null) {
            return false;
        }
        String n = name.toLowerCase(Locale.ROOT);
        return n.startsWith("docker") || n.startsWith("br-") || n.startsWith("veth")
                || n.startsWith("virbr") || n.startsWith("vmnet") || n.startsWith("vboxnet");
    }

    /**
     * @param address dirección a clasificar
     * @return true si es una IPv4 de red local (no loopback, no IPv6, no pública)
     */
    static boolean isLanIpv4(InetAddress address) {
        return address instanceof Inet4Address
                && !address.isLoopbackAddress()
                && address.isSiteLocalAddress();
    }
}
