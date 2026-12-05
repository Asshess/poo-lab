package ve.ucab.crystalheist.server.spike;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import ve.ucab.crystalheist.net.ProtocolException;

/**
 * Cliente de prueba del spike F0: se conecta al relay, envía un saludo y
 * muestra los mensajes que reciba de los demás. Sirve para la verificación
 * manual del issue 5 ("los 3 intercambian texto"):
 *
 * <pre>
 * java -cp server/target/server.jar ve.ucab.crystalheist.server.spike.SpikeClient --port 5555 --name Ana
 * java -cp server/target/server.jar ve.ucab.crystalheist.server.spike.SpikeClient --port 5555 --name Luis
 * java -cp server/target/server.jar ve.ucab.crystalheist.server.spike.SpikeClient --port 5555 --name Mabel
 * </pre>
 *
 * <p>Cada uno debe ver los saludos de los otros dos y salir solo cuando
 * hayan llegado. El relay reenvía su historial a quien se conecta tarde,
 * y este probe descarta mensajes repetidos (el historial incluye el saludo
 * propio y los reenvíos pueden duplicarse).</p>
 */
public final class SpikeClient {

    private static final Logger LOG = Logger.getLogger(SpikeClient.class.getName());
    private static final int DEFAULT_PORT = 5555;
    private static final int DEFAULT_COUNT = 2;
    private static final int DEFAULT_WAIT_SECONDS = 10;

    private SpikeClient() {
    }

    public static void main(String[] args) {
        String host = "localhost";
        int port = DEFAULT_PORT;
        String name = "Cliente";
        int count = DEFAULT_COUNT;
        int waitSeconds = DEFAULT_WAIT_SECONDS;
        for (int i = 0; i + 1 < args.length; i++) {
            switch (args[i]) {
                case "--host" -> {
                    host = args[i + 1];
                    i++;
                }
                case "--port" -> {
                    port = Integer.parseInt(args[i + 1]);
                    i++;
                }
                case "--name" -> {
                    name = args[i + 1];
                    i++;
                }
                case "--count" -> {
                    count = Integer.parseInt(args[i + 1]);
                    i++;
                }
                case "--wait-seconds" -> {
                    waitSeconds = Integer.parseInt(args[i + 1]);
                    i++;
                }
                default -> LOG.warning("argumento desconocido: " + args[i]);
            }
        }

        try (Socket socket = new Socket(host, port)) {
            socket.setTcpNoDelay(true);
            socket.setSoTimeout(waitSeconds * 1000);
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            DataInputStream in = new DataInputStream(socket.getInputStream());

            SpikeProtocol.writeFrame(out, "hola de " + name);
            LOG.info("conectado a " + host + ":" + port + " como " + name);

            int received = 0;
            Set<String> vistos = new LinkedHashSet<>();
            while (received < count) {
                String message = SpikeProtocol.readFrame(in);
                if (message == null) {
                    break; // el relay cerró
                }
                if (vistos.add(message)) {
                    LOG.info("recibido: " + message);
                    received++;
                }
            }
            LOG.info("listo (" + received + "/" + count + " mensajes distintos)");
        } catch (ProtocolException e) {
            LOG.log(Level.SEVERE, "protocolo inválido", e);
            System.exit(1);
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "falló la conexión a " + host + ":" + port, e);
            System.exit(1);
        }
    }
}
