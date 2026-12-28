package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.net.Hello;
import ve.ucab.crystalheist.net.HelloAccepted;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.MessageCodec;
import ve.ucab.crystalheist.net.Ping;
import ve.ucab.crystalheist.net.Pong;

/**
 * Tests del {@link ClientSocket} con un {@code ServerSocket} real en
 * loopback: el framing de {@link MessageCodec} debe sobrevivir el viaje
 * completo (ida y vuelta), el cierre ordenado debe dar EOF limpio y la
 * conexión a un puerto muerto debe fallar claro.
 */
class ClientSocketTest {

    private ServerSocket server;
    private Socket serverSide;
    private DataInputStream serverIn;
    private DataOutputStream serverOut;

    @BeforeEach
    void conectar() throws IOException {
        this.server = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        this.server.setSoTimeout(5000);
    }

    @AfterEach
    void cerrar() {
        cerrarSilencioso(serverSide);
        cerrarSilencioso(server);
    }

    private static void cerrarSilencioso(AutoCloseable resource) {
        if (resource != null) {
            try {
                resource.close();
            } catch (Exception e) {
                // el recurso ya estaba cerrado
            }
        }
    }

    /** Acepta la conexión pendiente y devuelve los flujos del lado servidor. */
    private void aceptar() throws IOException {
        serverSide = server.accept();
        serverIn = new DataInputStream(serverSide.getInputStream());
        serverOut = new DataOutputStream(serverSide.getOutputStream());
    }

    @Test
    void elFramingSobreviveLaIdaYVueltaPorTcp() throws Exception {
        Socket clientSocket = new Socket("127.0.0.1", server.getLocalPort());
        aceptar();
        try (ClientSocket client = new ClientSocket(clientSocket, () -> 0L, 0L)) {
            client.write(new Hello(42, "Ana", "clave"));
            Message recibido = MessageCodec.read(serverIn);
            assertEquals(new Hello(42, "Ana", "clave"), recibido,
                    "lo que el cliente escribe, el servidor lo lee igual");

            client.write(new Ping(1234L));
            assertEquals(new Ping(1234L), MessageCodec.read(serverIn));

            MessageCodec.write(new HelloAccepted(1, false), serverOut);
            serverOut.flush();
            assertEquals(new HelloAccepted(1, false), client.read(),
                    "lo que el servidor escribe, el cliente lo lee igual");
        }
    }

    @Test
    void elCierreOrdenadoDelServidorDevuelveNullAlLector() throws Exception {
        Socket clientSocket = new Socket("127.0.0.1", server.getLocalPort());
        aceptar();
        try (ClientSocket client = new ClientSocket(clientSocket, () -> 0L, 0L)) {
            serverSide.shutdownOutput(); // EOF limpio, sin RST
            assertNull(client.read(), "fin de flujo ordenado: null, no excepción");
            assertTrue(client.read() == null);
        }
    }

    @Test
    void conectarALPuertoSinServidorLanzaIOException() throws IOException {
        int puerto = server.getLocalPort();
        cerrarSilencioso(server);
        server = null;
        IOException fallo = assertThrows(IOException.class,
                () -> ClientSocket.connect("127.0.0.1", puerto, 2000));
        assertNotNull(fallo);
    }

    /**
     * Regresión: la factory {@link ClientSocket#connect} no debe cerrar el
     * socket al devolverlo. Con la versión anterior el socket iba dentro de un
     * {@code try-with-resources} y el try lo cerraba justo después de construir
     * el {@link ClientSocket}; la primera {@code write} (el {@code Hello} del
     * lector) fallaba y el cliente terminaba desconectado sin que nadie lo viera.
     */
    @Test
    void conectarPorLaFactoryDevuelveUnSocketVivoYUsable() throws Exception {
        int puerto = server.getLocalPort();
        ClientSocket client = ClientSocket.connect("127.0.0.1", puerto, 2000);
        try {
            aceptar();
            client.write(new Hello(42, "Ana", ""));
            Message recibido = MessageCodec.read(serverIn);
            assertEquals(new Hello(42, "Ana", ""), recibido,
                    "después de connect(), la write debe llegar al servidor");
            assertFalse(client.isClosed(), "el socket no debe cerrarse al devolverlo");
        } finally {
            cerrarSilencioso(client);
        }
    }

    @Test
    void escribirDespuesDeCerrarLanzaIOException() throws IOException {
        Socket clientSocket = new Socket("127.0.0.1", server.getLocalPort());
        aceptar();
        ClientSocket client = new ClientSocket(clientSocket, () -> 0L, 0L);
        client.close();
        assertTrue(client.isClosed());
        assertThrows(IOException.class, () -> client.write(new Hello(42, "Ana", "")));
        // el cierre es idempotente
        client.close();
        assertTrue(client.isClosed());
    }

    @Test
    void elHiloDePingEscribeAPuntualidad() throws Exception {
        // intervalo de 50 ms: en 3 s deben llegar varios Ping
        Socket cliente = new Socket("127.0.0.1", server.getLocalPort());
        Socket servidor = server.accept();
        try (ClientSocket client =
                new ClientSocket(cliente, System::currentTimeMillis, 50L)) {
            DataInputStream in = new DataInputStream(servidor.getInputStream());
            int pings = 0;
            long inicio = System.currentTimeMillis();
            while (pings < 3 && System.currentTimeMillis() - inicio < 3000) {
                Message mensaje = MessageCodec.read(in);
                if (mensaje instanceof Ping) {
                    pings++;
                }
            }
            assertTrue(pings >= 3, "el hilo de ping debe escribir al menos 3 en 3 s");
        } finally {
            cerrarSilencioso(servidor);
        }
    }
}
