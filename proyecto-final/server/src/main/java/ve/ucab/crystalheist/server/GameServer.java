package ve.ucab.crystalheist.server;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Random;
import java.util.logging.Level;
import java.util.logging.Logger;
import ve.ucab.crystalheist.map.MapGenerator;
import ve.ucab.crystalheist.map.RuleBasedMapGenerator;
import ve.ucab.crystalheist.net.ErrorCode;
import ve.ucab.crystalheist.net.ErrorMsg;
import ve.ucab.crystalheist.util.Clock;

/**
 * Servidor de Crystal Heist (doc 04 §3): {@link ServerSocket} + hilo de
 * accept; una {@link ClientSession} por cliente (hilo lector y escritor).
 * Arranca el {@link RoomManager} (sala única pre-creada) y aplica los
 * topes de conexiones del enunciado: la que no cupo recibe
 * {@code SERVIDOR_LLENO} y se cierra (decisión 10).
 *
 * <p>Arranque y parada: {@link #start()} une el socket y arranca el
 * acceptor; {@link #stop()} cierra el socket y la sala. Los hilos son
 * daemon: no mantienen vivo al JVM si el main se detiene.</p>
 */
public final class GameServer {

    private static final Logger LOG = Logger.getLogger(GameServer.class.getName());

    private final ServerConfig config;
    private final RoomManager manager;
    private ServerSocket serverSocket;
    private Thread acceptor;

    /**
     * Crea el servidor con el generador estándar y una fuente de aleatoriedad
     * sembrada con el reloj de pared (regla 4 de {@code AGENTS.md}). El
     * código de sala y las semillas de partida salen de ahí: una semilla
     * fija (vía {@code --seed}) hace la partida reproducible; sin ella la
     * semilla es imprevisible, pero SIEMPRE hay una fuente inyectada y los
     * tests deterministas usan el constructor de 4 argumentos con su propio
     * {@code Random}.
     *
     * @param config configuración de red
     * @param clock reloj de tiempo de pared (reloj inyectado, regla 4)
     */
    public GameServer(ServerConfig config, Clock clock) {
        this(config, clock, RuleBasedMapGenerator.standard(),
                new Random(System.nanoTime()));
    }

    /**
     * Crea el servidor con la fuente de aleatoriedad inyectada (regla 4):
     * {@code ServerMain} usa {@code new Random(--seed)} para partidas
     * reproducibles y {@code new Random(System.nanoTime())} por defecto; los
     * tests usan {@code FixedMapGenerator} y un {@code Random} con semilla
     * para tener geometría y semillas conocidas.
     *
     * @param config configuración de red
     * @param clock reloj de tiempo de pared
     * @param mapGenerator generador de mapas de las partidas
     * @param random aleatorio para el código de sala y las semillas (siempre
     *               inyectado, nunca {@code new Random()} suelto)
     */
    public GameServer(ServerConfig config, Clock clock, MapGenerator mapGenerator,
            Random random) {
        this.config = config;
        this.manager = new RoomManager(config, clock,
                RoomManager.generateRoomCode(random), mapGenerator, random);
    }

    /** @return el puerto real de escucha (distinto de {@code config.port()} si este era 0). */
    public int port() {
        return serverSocket == null ? config.port() : serverSocket.getLocalPort();
    }

    /** @return el código de la sala (se loguea al arrancar). */
    public String roomCode() {
        return manager.roomCode();
    }

    /** @return el gestor de sala (lo usan los tests). */
    public RoomManager manager() {
        return manager;
    }

    /**
     * @return cuántos jugadores hay conectados (el menú LAN lo muestra al
     *         alojar, doc 13 §4.2)
     */
    public int playersConnected() {
        return manager.playersConnected();
    }

    /**
     * Une el socket al puerto configurado y arranca el hilo de accept.
     * Escucha en todas las interfaces ({@code 0.0.0.0}) para que en LAN los
     * demás puedan entrar (doc 13 §4.2). Si el puerto está ocupado, cierra
     * el socket y relanza la {@code IOException} (el menú muestra "Puerto en
     * uso").
     */
    public void start() throws IOException {
        serverSocket = new ServerSocket();
        try {
            serverSocket.setReuseAddress(true);
            serverSocket.bind(new InetSocketAddress(config.port()));
        } catch (IOException e) {
            serverSocket.close();
            serverSocket = null;
            throw e;
        }
        acceptor = new Thread(this::acceptLoop, "acceptor");
        acceptor.setDaemon(true);
        acceptor.start();
        LOG.info(() -> "Crystal Heist escuchando en el puerto " + port()
                + (manager.isSingleRoom()
                        ? " (código de sala: " + manager.roomCode() + ")"
                        : " (salas múltiples, máx. " + config.maxRooms() + ")"));
    }

    private void acceptLoop() {
        while (!serverSocket.isClosed()) {
            Socket socket;
            try {
                socket = serverSocket.accept();
            } catch (IOException e) {
                if (serverSocket.isClosed()) {
                    return;
                }
                LOG.log(Level.FINE, "accept falló: " + e.getMessage());
                continue;
            }
            int id = manager.nextClientId();
            LOG.fine(() -> "conexión " + id + " de " + socket.getRemoteSocketAddress());
            ClientSession session = new ClientSession(id, socket, config, manager,
                    new MessageRateLimiter(manager.clock(), config.maxMessagesPerSecond()));
            boolean fits = manager.tryRegister(session);
            try {
                session.start();
            } catch (IOException e) {
                LOG.log(Level.FINE, () -> "cliente " + id + ": fallo abriendo flujos: "
                        + e.getMessage());
                manager.clientLeft(id);
                continue;
            }
            if (!fits) {
                session.send(new ErrorMsg(ErrorCode.SERVIDOR_LLENO));
                session.close(); // el escritor drena el ErrorMsg antes de salir
            }
        }
    }

    /** Cierra el socket de escucha y la sala (idempotente). */
    public void stop() {
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException e) {
                LOG.fine(() -> "cerrando socket de escucha: " + e.getMessage());
            }
        }
        if (acceptor != null) {
            try {
                acceptor.join(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        manager.shutdown();
    }
}
