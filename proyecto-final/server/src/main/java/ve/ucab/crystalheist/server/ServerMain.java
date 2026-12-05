package ve.ucab.crystalheist.server;

import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;
import ve.ucab.crystalheist.server.spike.SpikeRelay;

/**
 * Punto de entrada del servidor (spike F0): levanta el relay TCP y lo
 * deja corriendo. En F2 se reemplaza por las salas + game loop
 * (ver {@code docs/plan/04} y {@code 15}).
 *
 * <pre>java -jar server/target/server.jar --port 5555</pre>
 */
public final class ServerMain {

    private static final Logger LOG = Logger.getLogger(ServerMain.class.getName());
    static final int DEFAULT_PORT = 5555;

    private ServerMain() {
    }

    public static void main(String[] args) {
        int port = parsePort(args);
        try (SpikeRelay relay = new SpikeRelay(port)) {
            relay.start();
            LOG.info("Spike relay escuchando en el puerto " + relay.port()
                    + " (Ctrl+C para detener)");
            Runtime.getRuntime().addShutdownHook(new Thread(relay::stop, "spike-shutdown"));
            relay.await();
        } catch (NumberFormatException e) {
            LOG.log(Level.SEVERE, "puerto inválido: " + e.getMessage());
            System.exit(2);
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "no se pudo abrir el puerto " + port, e);
            System.exit(1);
        }
    }

    /** Lee {@code --port NNNN}; por defecto 5555 (puerto provisional, ver decisiones.md). */
    static int parsePort(String[] args) {
        for (int i = 0; i + 1 < args.length; i++) {
            if ("--port".equals(args[i])) {
                return Integer.parseInt(args[i + 1]);
            }
        }
        return DEFAULT_PORT;
    }
}
