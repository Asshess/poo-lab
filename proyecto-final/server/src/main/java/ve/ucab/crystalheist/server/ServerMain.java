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
 *                                    [--dev] [--seed SEMILLA]
 * </pre>
 *
 * <p>Arranca el {@link GameServer} con la configuración estándar del
 * enunciado ({@link ServerConfig#defaultConfig(int, String)}) y espera la
 * interrupción (Ctrl-C o {@code kill}): el hook de apagado cierra el
 * socket de escucha y la sala.</p>
 *
 * <p>{@code --seed} siembra la fuente de aleatoriedad (códigos de sala y
 * semillas de partida, regla 4 de {@code AGENTS.md}): con la misma semilla
 * la partida es reproducible; sin ella la semilla es imprevisible pero
 * siempre hay una fuente inyectada.</p>
 */
public final class ServerMain {

    private static final Logger LOG = Logger.getLogger(ServerMain.class.getName());

    private ServerMain() {
    }

    /**
     * Arranca el servidor headless: configura el logging, interpreta las
     * banderas ({@code --port}, {@code --password}, {@code --dev},
     * {@code --seed}), inyecta la fuente de aleatoriedad (regla 4 de
     * {@code AGENTS.md}), crea el {@link GameServer} con su hook de apagado y
     * espera la interrupción (Ctrl-C).
     *
     * @param args banderas de arranque (ver el Javadoc de la clase)
     */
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
        // F4 fase 5 (doc 16 §2): --dev es una bandera suelta (sin valor);
        // --port y --password siguen pidiendo argumento. --seed (F5) pide
        // argumento long.
        boolean dev = false;
        Long seed = null;
        for (int i = 0; i < args.length; i++) {
            if ("--dev".equals(args[i])) {
                dev = true;
            } else if (i < args.length - 1 && "--port".equals(args[i])) {
                port = Integer.parseInt(args[++i]);
            } else if (i < args.length - 1 && "--password".equals(args[i])) {
                password = args[++i];
            } else if (i < args.length - 1 && "--seed".equals(args[i])) {
                seed = Long.parseLong(args[++i]);
            }
        }

        ServerConfig config = ServerConfig.defaultConfig(port, password);
        if (dev) {
            config = config.withDevMode(true);
            LOG.info("Modo desarrollo (--dev): el lobby mostrará el panel de interruptores");
        }
        // Regla 4 (AGENTS.md): la fuente de aleatoriedad SIEMPRE se inyecta.
        // Sin --seed la semilla es imprevisible (código de sala y semillas de
        // partida no reproducibles); con --seed la partida es determinista.
        java.util.Random random = seed == null
                ? new java.util.Random(System.nanoTime())
                : new java.util.Random(seed);
        if (seed != null) {
            LOG.info("Semilla inyectada (--seed " + seed + "): la partida es reproducible");
        }
        GameServer server = new GameServer(config, new SystemClock(),
                ve.ucab.crystalheist.map.RuleBasedMapGenerator.standard(), random);
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "apagado"));
        server.start();

        LOG.info(() -> "Listo para conexiones (Ctrl-C para detener)");
        Thread.currentThread().join();
    }
}
