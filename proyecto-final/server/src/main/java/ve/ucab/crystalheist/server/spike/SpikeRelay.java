package ve.ucab.crystalheist.server.spike;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;
import ve.ucab.crystalheist.net.ProtocolException;

/**
 * Relay TCP del spike F0 (issue 5): acepta conexiones y reenvía cada
 * mensaje recibido a los demás clientes conectados. Prueba la pila de red
 * (sockets, hilos, framing) antes de que F2 construya salas y game loop.
 *
 * <p>No es el protocolo final: el contenido es texto plano y no hay salas.
 * Un hilo por cliente, y la escritura a cada socket es atómica por
 * conexión (ver {@code docs/plan/04}, sección de hilos).</p>
 *
 * <p>El relay guarda un <b>historial acotado</b> de los últimos mensajes y
 * lo reenvía a cada cliente que se conecta: un cliente que llega tarde ve
 * los mensajes previos, igual que en la sala real de F2 (join → estado).
 * Sin esto, el último en conectarse perdería los saludos enviados antes de
 * su registro y la verificación manual del issue 5 sería una carrera.</p>
 */
public final class SpikeRelay implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(SpikeRelay.class.getName());

    /** Mensajes que se reenvían a cada cliente nuevo (acotado). */
    private static final int MAX_HISTORY = 64;

    private final ServerSocket serverSocket;
    private final List<ClientConn> clients = new ArrayList<>();
    private final Deque<String> history = new ArrayDeque<>();
    private final Object historyLock = new Object();
    private final AtomicInteger connected = new AtomicInteger();
    private final Object clientLock = new Object();
    private final Thread acceptThread;
    private volatile boolean running = true;

    /**
     * @param port puerto a escuchar; 0 deja que el sistema elija uno
     *             libre (para los tests)
     */
    public SpikeRelay(int port) throws IOException {
        this.serverSocket = new ServerSocket(port);
        this.acceptThread = new Thread(this::acceptLoop, "spike-relay-accept");
    }

    /** Puerto real (distinto de 0 si se pidió puerto efímero). */
    public int port() {
        return serverSocket.getLocalPort();
    }

    /** Lanza el hilo que acepta conexiones. */
    public void start() {
        acceptThread.start();
    }

    /** Bloquea hasta que el hilo de aceptación termine. */
    public void await() {
        try {
            acceptThread.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Espera a que se conecten al menos {@code n} clientes.
     *
     * @return true si llegaron a tiempo
     */
    public boolean awaitClients(int n, Duration timeout) throws InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        synchronized (clientLock) {
            while (connected.get() < n) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) {
                    return connected.get() >= n;
                }
                clientLock.wait(Math.max(1, remaining / 1_000_000), (int) (remaining % 1_000_000));
            }
        }
        return true;
    }

    /** Detiene el relay: cierra el servidor y a los clientes conectados. */
    public void stop() {
        running = false;
        try {
            serverSocket.close();
        } catch (IOException e) {
            LOG.log(Level.FINE, "error cerrando el puerto del relay", e);
        }
        synchronized (clients) {
            for (ClientConn conn : clients) {
                conn.close();
            }
            clients.clear();
        }
        await();
    }

    @Override
    public void close() {
        stop();
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                socket.setTcpNoDelay(true);
                ClientConn conn = new ClientConn(socket);
                synchronized (clients) {
                    clients.add(conn);
                }
                synchronized (clientLock) {
                    connected.incrementAndGet();
                    clientLock.notifyAll();
                }
                // Reenvía el historial antes de que el hilo de lectura arranque:
                // así un cliente que llega tarde ve los mensajes previos.
                List<String> snapshot;
                synchronized (historyLock) {
                    snapshot = List.copyOf(history);
                }
                for (String message : snapshot) {
                    conn.send(message.getBytes(StandardCharsets.UTF_8));
                }
                conn.start();
                LOG.info("cliente conectado: " + socket.getRemoteSocketAddress());
            } catch (IOException e) {
                if (running) {
                    LOG.log(Level.INFO, "error aceptando conexiones", e);
                }
                break;
            }
        }
    }

    /** Quita el cliente solo la primera vez que se llame (es idempotente). */
    private void removeClient(ClientConn conn) {
        boolean removed;
        synchronized (clients) {
            removed = clients.remove(conn);
        }
        if (removed) {
            synchronized (clientLock) {
                connected.decrementAndGet();
            }
            LOG.info("cliente desconectado: " + conn.socket.getRemoteSocketAddress());
        }
    }

    private void broadcast(ClientConn origin, byte[] payload) {
        String message = new String(payload, StandardCharsets.UTF_8);
        synchronized (historyLock) {
            history.addLast(message);
            while (history.size() > MAX_HISTORY) {
                history.pollFirst();
            }
        }
        synchronized (clients) {
            for (ClientConn conn : clients) {
                if (conn != origin) {
                    conn.send(payload);
                }
            }
        }
    }

    /** Conexión de un cliente: lee frames y los reenvía a los demás. */
    private final class ClientConn extends Thread {

        private final Socket socket;
        private final DataOutputStream out;
        private final Object sendLock = new Object();

        ClientConn(Socket socket) throws IOException {
            super("spike-relay-client-" + socket.getRemoteSocketAddress());
            this.socket = socket;
            this.out = new DataOutputStream(socket.getOutputStream());
            setDaemon(true);
        }

        @Override
        public void run() {
            try (DataInputStream in = new DataInputStream(socket.getInputStream())) {
                String message;
                while (running && (message = SpikeProtocol.readFrame(in)) != null) {
                    broadcast(this, message.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
            } catch (ProtocolException e) {
                LOG.log(Level.WARNING, "protocolo inválido, desconectando a "
                        + socket.getRemoteSocketAddress(), e);
            } catch (IOException e) {
                LOG.log(Level.FINE, "cliente cerrado: " + socket.getRemoteSocketAddress(), e);
            } finally {
                close();
                removeClient(this);
            }
        }

        /** Escribe un frame (longitud + payload) para el cliente. */
        void send(byte[] payload) {
            try {
                synchronized (sendLock) {
                    out.writeInt(payload.length);
                    out.write(payload);
                    out.flush();
                }
            } catch (IOException e) {
                close();
                removeClient(this);
            }
        }

        void close() {
            try {
                socket.close();
            } catch (IOException e) {
                LOG.log(Level.FINE, "error cerrando el socket", e);
            }
        }
    }
}
