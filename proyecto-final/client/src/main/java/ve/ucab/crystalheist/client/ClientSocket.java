package ve.ucab.crystalheist.client;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.util.function.LongSupplier;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.MessageCodec;
import ve.ucab.crystalheist.net.Ping;
import ve.ucab.crystalheist.net.Protocol;
import ve.ucab.crystalheist.net.ProtocolException;

/**
 * Transporte del cliente (doc 04 §4): un {@link Socket} con
 * {@code TCP_NODELAY} (los mensajes de juego no pueden esperar a Nagle),
 * framing por {@link MessageCodec} y un hilo de {@code Ping} cada 2 s
 * (el servidor ecoa con {@code Pong} para medir latencia; si no ve nada
 * en 10 s, cierra la conexión — doc 15 §7).
 *
 * <p>Un solo escritor: {@link #write} se protege con un candado propio
 * (lo llaman el hilo de la {@link NetSession} para las intenciones y el
 * hilo de ping), y la lectura la hace solo el hilo de la sesión.</p>
 */
public final class ClientSocket implements NetConnection {

    /** Intervalo de {@code Ping} de producción (2 s, doc 15 §7). */
    public static final long PING_INTERVAL_MILLIS = 2000;

    /** Tiempo de espera del lector; el servidor cierra a los 10 s (doc 15 §7). */
    public static final int SOCKET_TIMEOUT_MILLIS = 10_000;

    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final Thread pingThread;

    /**
     * Canal por el que salen los {@code Ping}. Por defecto este mismo
     * socket; el {@link LaggySocket} se engancha aquí al envolverlo
     * ({@code --lag}) para que el Ping no esquive la latencia simulada.
     */
    private volatile NetConnection pingOutbound;
    private final Object writeLock = new Object();
    private volatile boolean closed;

    /**
     * @param socket socket ya conectado
     * @param clock reloj en ms para las marcas de {@code Ping}
     * @param pingIntervalMillis intervalo de ping en ms (0 = sin hilo de ping,
     *                           para tests)
     * @throws IOException si falla la configuración del socket
     */
    public ClientSocket(Socket socket, LongSupplier clock, long pingIntervalMillis)
            throws IOException {
        socket.setTcpNoDelay(true);
        socket.setKeepAlive(true);
        socket.setSoTimeout(SOCKET_TIMEOUT_MILLIS);
        this.socket = socket;
        this.in = new DataInputStream(socket.getInputStream());
        this.out = new DataOutputStream(socket.getOutputStream());
        this.pingThread = pingIntervalMillis <= 0 ? null : newThread(clock, pingIntervalMillis);
        if (pingThread != null) {
            pingThread.start();
        }
    }

    private Thread newThread(LongSupplier clock, long pingIntervalMillis) {
        Thread thread = new Thread(() -> {
            while (!closed) {
                try {
                    Thread.sleep(pingIntervalMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                if (closed) {
                    return;
                }
                try {
                    NetConnection out = pingOutbound;
                    (out == null ? this : out).write(new Ping(clock.getAsLong()));
                } catch (IOException e) {
                    return; // el canal murió: el hilo de la sesión lo gestiona
                }
            }
        }, "client-ping");
        thread.setDaemon(true);
        return thread;
    }

    /**
     * Abre la conexión a un servidor.
     *
     * @param host nombre o IP del servidor
     * @param port puerto TCP
     * @param connectTimeoutMillis tope para el establecimiento de la conexión
     * @return el socket conectado, listo para leer
     * @throws IOException si no se puede conectar
     */
    public static ClientSocket connect(String host, int port, int connectTimeoutMillis)
            throws IOException {
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, port), connectTimeoutMillis);
        } catch (IOException e) {
            // solo se cierra si la conexión falló: si prospera, el socket
            // pasa a ser propiedad del ClientSocket (que lo cierra en close()).
            try {
                socket.close();
            } catch (IOException ignored) {
                // cerrar un socket que ya estaba cerrado no es un error
            }
            throw e;
        }
        return new ClientSocket(socket, System::currentTimeMillis, PING_INTERVAL_MILLIS);
    }

    /**
     * @throws IOException si falla el transporte
     * @throws ProtocolException si el framing es inválido
     */
    @Override
    public Message read() throws IOException, ProtocolException {
        if (closed) {
            return null;
        }
        try {
            return MessageCodec.read(in);
        } catch (SocketException e) {
            // el socket murió (RST o cierre forzado): el canal está muerto
            closed = true;
            throw e;
        }
    }

    /**
     * Codifica el mensaje con el codec tipado y lo escribe en el canal.
     * Sincronizado con el hilo de ping: ambos pueden escribir a la vez. Un
     * {@link ProtocolException} al codificar se envuelve en
     * {@link IOException}.
     *
     * @param message mensaje a enviar
     */
    @Override
    public void write(Message message) throws IOException {
        synchronized (writeLock) {
            if (closed) {
                throw new SocketException("conexión cerrada");
            }
            try {
                MessageCodec.write(message, out);
                out.flush();
            } catch (ProtocolException e) {
                throw new IOException("mensaje inválido al codificarlo: " + e.getMessage(), e);
            }
        }
    }

    /**
     * Cierra el canal (idempotente) e interrumpe el hilo de ping; las lecturas
     * y escrituras posteriores ven el socket cerrado.
     */
    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            socket.close();
        } catch (IOException e) {
            // cerrar un socket ya cerrado no es un error
        }
        if (pingThread != null) {
            pingThread.interrupt();
        }
    }

    /** @return true si el canal fue cerrado. */
    public boolean isClosed() {
        return closed;
    }

    /**
     * Hace que los {@code Ping} periódicos salgan por otro canal
     * (p. ej. el {@link LaggySocket} que envuelve a este socket con
     * {@code --lag}); así el ping medido incluye la latencia simulada de
     * ida y vuelta en vez de solo la de vuelta.
     *
     * @param outbound canal decorado que reemplaza a este socket para Ping
     */
    void routePingsThrough(NetConnection outbound) {
        this.pingOutbound = outbound;
    }

    /** @return la versión de protocolo que habla este cliente. */
    public static int protocolVersion() {
        return Protocol.VERSION;
    }
}
