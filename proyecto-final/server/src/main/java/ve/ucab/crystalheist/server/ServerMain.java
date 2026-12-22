package ve.ucab.crystalheist.server;

import java.util.logging.ConsoleHandler;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.Logger;
import ve.ucab.crystalheist.util.SystemClock;

/**
 * Punto de entrada del servidor headless (doc 10 §4):
 *
 * <pre>
 * java -jar server/target/server.jar [--port 5555] [--password CLAVE]
 * </pre>
 *
 * <p>Arranca el {@link GameServer} con la configuración estándar del
 * enunciado ({@link ServerConfig#defaultConfig(int, String)}) y espera la
 * interrupción (Ctrl-C o {@code kill}): el hook de apagado cierra el
 * socket de escucha y la sala.</p>
 */
public final class ServerMain {

    private static final Logger LOG = Logger.getLogger(ServerMain.class.getName());

    private ServerMain() {
    }

    public static void main(String[] args) throws Exception {
        LogManager.getLogManager().reset();
        for (java.util.logging.Handler handler : Logger.getLogger("").getHandlers()) {
            Logger.getLogger("").removeHandler(handler);
        }
        ConsoleHandler console = new ConsoleHandler();
        console.setLevel(Level.INFO);
        Logger.getLogger("").addHandler(console);
        Logger.getLogger("").setLevel(Level.INFO);

        int port = 5555;
        String password = "";
        for (int i = 0; i < args.length - 1; i++) {
            if ("--port".equals(args[i])) {
                port = Integer.parseInt(args[++i]);
            } else if ("--password".equals(args[i])) {
                password = args[++i];
            }
        }

        GameServer server = new GameServer(ServerConfig.defaultConfig(port, password),
                new SystemClock());
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "apagado"));
        server.start();

        LOG.info(() -> "Listo para conexiones (Ctrl-C para detener)");
        Thread.currentThread().join();
    }
}
