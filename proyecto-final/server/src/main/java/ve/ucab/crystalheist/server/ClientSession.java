package ve.ucab.crystalheist.server;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import ve.ucab.crystalheist.net.ErrorMsg;
import ve.ucab.crystalheist.net.Hello;
import ve.ucab.crystalheist.net.HelloAccepted;
import ve.ucab.crystalheist.net.HelloValidator;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.MessageCodec;
import ve.ucab.crystalheist.net.Ping;
import ve.ucab.crystalheist.net.Pong;
import ve.ucab.crystalheist.net.ProtocolException;

/**
 * Una conexión de cliente (doc 04 §3): un hilo lector y un hilo escritor.
 * El lector valida el {@code Hello} (5 s), responde el {@link Ping} con
 * {@link Pong} (keepalive, doc 15 §7), aplica el límite de mensajes/s y
 * entrega el resto al {@code RoomManager} (que lo convierte en comando de
 * sala). El escritor es el único que toca el socket de salida y drena la
 * {@code outbox}: si la cola se llena, se descarta el mensaje
 * más viejo (los snapshots son la mayoría, doc 04 §5) en vez de bloquear
 * al hilo de la sala.
 *
 * <p>Timeouts con {@code setSoTimeout}: 5 s para el {@code Hello}, 10 s de
 * inactividad después (el cliente manda {@link Ping} cada 2 s, doc 15 §7).
 * Una {@link ProtocolException} cierra solo esta conexión; el servidor
 * sigue corriendo (decisión 8). Al cerrar, el escritor drena la cola antes
 * de salir, para que un {@link ErrorMsg} final llegue al cliente.</p>
 */
public final class ClientSession {

    private static final Logger LOG = Logger.getLogger(ClientSession.class.getName());
    private static final long WRITER_POLL_MILLIS = 250;

    private final int id;
    private final Socket socket;
    private final ServerConfig config;
    private final RoomManager manager;
    private final MessageRateLimiter rateLimiter;
    private final ArrayBlockingQueue<Message> outbox;
    private final Object closeLock = new Object();
    private DataOutputStream out;
    private Thread writer;
    private volatile boolean open = true;

    ClientSession(int id, Socket socket, ServerConfig config, RoomManager manager,
            MessageRateLimiter rateLimiter) {
        this.id = id;
        this.socket = socket;
        this.config = config;
        this.manager = manager;
        this.rateLimiter = rateLimiter;
        this.outbox = new ArrayBlockingQueue<>(config.snapshotOutboxCapacity());
    }

    /** Abre los flujos del socket y arranca los hilos lector y escritor. */
    void start() throws IOException {
        socket.setTcpNoDelay(true);
        socket.setKeepAlive(true);
        socket.setSoTimeout((int) config.helloTimeoutMillis());
        out = new DataOutputStream(socket.getOutputStream());
        DataInputStream in = new DataInputStream(socket.getInputStream());
        Thread reader = new Thread(() -> readLoop(in), "cliente-" + id + "-lector");
        writer = new Thread(this::writeLoop, "cliente-" + id + "-escritor");
        reader.setDaemon(true);
        writer.setDaemon(true);
        reader.start();
        writer.start();
    }

    /** @return el id asignado por el servidor. */
    public int id() {
        return id;
    }

    /**
     * @return la IP remota sin puerto (para el límite por IP): el puerto de
     *         la conexión local cambia en cada conexión, así que incluirlo
     *         haría que cada conexión contara como una IP distinta.
     */
    public String remoteAddress() {
        if (socket.getRemoteSocketAddress() instanceof java.net.InetSocketAddress isa) {
            return isa.getAddress().getHostAddress();
        }
        return String.valueOf(socket.getRemoteSocketAddress());
    }

    /**
     * Coloca un mensaje en la cola de salida; si está llena, descarta el
     * más viejo (doc 04 §5: un snapshot atrasado no sirve). Lo llaman el
     * hilo de la sala y los hilos de red.
     */
    public void send(Message message) {
        if (!open) {
            return;
        }
        while (!outbox.offer(message)) {
            Message dropped = outbox.poll();
            if (dropped == null) {
                break;
            }
            LOG.fine(() -> "cliente " + id + ": outbox lleno, se descarta "
                    + dropped.type());
        }
    }

    /**
     * Cierra la conexión (idempotente) y avisa al gestor una sola vez.
     * El aviso va por el {@link RoomManager#clientLeft(int)} atómico, no
     * por una bandera local: si el lector y el escritor mueren al mismo
     * tiempo, solo el primero gana. Antes de cerrar el socket se espera a
     * que el escritor drene la outbox para que un {@code ErrorMsg} final
     * (p. ej. {@code SERVIDOR_LLENO}) llegue al cliente.
     */
    public void close() {
        Thread w;
        synchronized (closeLock) {
            if (!open) {
                return;
            }
            open = false;
            w = writer;
        }
        if (w != null && w != Thread.currentThread() && w.isAlive()) {
            try {
                w.join(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        try {
            socket.close();
        } catch (IOException e) {
            LOG.fine(() -> "cliente " + id + ": cerrando socket: " + e.getMessage());
        }
        manager.clientLeft(id);
    }

    /** @return true si la conexión sigue viva. */
    public boolean isOpen() {
        return open;
    }

    private void readLoop(DataInputStream in) {
        boolean helloDone = false;
        try {
            while (open) {
                Message message = MessageCodec.read(in);
                if (message == null) {
                    break; // EOF ordenado: el cliente cerró
                }
                if (!helloDone) {
                    if (!(message instanceof Hello hello)) {
                        throw new ProtocolException(
                                "el primer mensaje debe ser Hello, llegó " + message.type());
                    }
                    if (!handleHello(hello)) {
                        return;
                    }
                    helloDone = true;
                    socket.setSoTimeout((int) config.idleTimeoutMillis());
                    continue;
                }
                if (message instanceof Ping ping) {
                    // El eco no cuenta contra el límite de mensajes: es el
                    // keepalive que mantiene viva la conexión (doc 15 §7).
                    send(new Pong(ping.timestamp()));
                    continue;
                }
                if (!rateLimiter.accept()) {
                    LOG.fine(() -> "cliente " + id + ": mensaje ignorado (límite de "
                            + config.maxMessagesPerSecond() + "/s)");
                    continue;
                }
                manager.dispatch(id, message);
            }
        } catch (ProtocolException e) {
            LOG.log(Level.FINE, "cliente " + id + ": protocolo inválido, cerrando", e);
        } catch (IOException e) {
            LOG.fine(() -> "cliente " + id + ": lector terminado: " + e.getMessage());
        }
        close();
    }

    /**
     * Valida el Hello (versión, clave, nombre): si pasa, acepta y el
     * gestor lo inscribe en la sala; si no, {@link ErrorMsg} y cierre.
     *
     * @return false si el saludo se rechazó (el lector debe terminar)
     */
    private boolean handleHello(Hello hello) {
        HelloValidator.Result result = HelloValidator.validate(hello, config.password());
        if (!result.accepted()) {
            LOG.fine(() -> "cliente " + id + ": Hello rechazado: " + result.error());
            send(new ErrorMsg(result.error()));
            close();
            return false;
        }
        // F4 fase 5 (V6, doc 16 §2): el flag --dev viaja en el
        // HelloAccepted para que el cliente sepa si mostrar el panel de
        // interruptores al anfitrión en el lobby.
        send(new HelloAccepted(id, config.devMode()));
        manager.helloAccepted(id, result.name());
        return true;
    }

    private void writeLoop() {
        try {
            while (true) {
                Message message = outbox.poll(WRITER_POLL_MILLIS, TimeUnit.MILLISECONDS);
                if (message == null) {
                    if (!open) {
                        break; // cerró: la cola ya está drenada
                    }
                    continue;
                }
                MessageCodec.write(message, out);
                out.flush();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            LOG.fine(() -> "cliente " + id + ": escritor terminado: " + e.getMessage());
            close();
        } catch (ProtocolException e) {
            LOG.fine(() -> "cliente " + id + ": fallo serializando: " + e.getMessage());
            close();
        }
    }
}
