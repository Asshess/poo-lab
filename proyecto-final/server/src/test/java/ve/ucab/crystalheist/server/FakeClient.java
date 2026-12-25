package ve.ucab.crystalheist.server;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import ve.ucab.crystalheist.net.Hello;
import ve.ucab.crystalheist.net.HelloAccepted;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.MessageCodec;
import ve.ucab.crystalheist.net.MessageType;
import ve.ucab.crystalheist.net.ProtocolException;

/**
 * Cliente de prueba sin gráficos (tests de integración de la fase 2):
 * socket real sobre {@link MessageCodec}, con timeout de lectura.
 */
final class FakeClient implements AutoCloseable {

    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final List<Message> skipped = new ArrayList<>();

    private FakeClient(Socket socket) throws IOException {
        this.socket = socket;
        this.in = new DataInputStream(socket.getInputStream());
        this.out = new DataOutputStream(socket.getOutputStream());
    }

    static FakeClient connect(int port) throws IOException {
        Socket socket = new Socket("127.0.0.1", port);
        socket.setTcpNoDelay(true);
        socket.setKeepAlive(true);
        socket.setSoTimeout(8000);
        return new FakeClient(socket);
    }

    void send(Message message) throws IOException {
        try {
            MessageCodec.write(message, out);
            out.flush();
        } catch (ProtocolException e) {
            throw new IllegalStateException("fallo escribiendo " + message.type(), e);
        }
    }

    /**
     * Saluda y espera el {@code HelloAccepted}.
     *
     * @return el id que el servidor le asignó
     */
    int join(int protocolVersion, String name, String password) throws IOException {
        send(new Hello(protocolVersion, name, password));
        Message accepted = readRaw(MessageType.HELLO_ACCEPTED);
        return ((HelloAccepted) accepted).yourId();
    }

    Message read() throws IOException {
        try {
            return MessageCodec.read(in);
        } catch (ProtocolException e) {
            throw new IllegalStateException("el servidor mandó un mensaje inválido", e);
        }
    }

    /**
     * Lee mensajes hasta el tipo pedido, guardando los intermedios en
     * {@link #skipped()}.
     *
     * @throws IOException por timeout del socket (falla el test)
     */
    Message readUntil(MessageType type) throws IOException {
        return readRaw(type);
    }

    /**
     * Lee un mensaje si llega dentro del plazo; si no llega nada, devuelve
     * {@code null} sin cerrar la conexión.
     *
     * @param millis plazo de espera en ms
     * @return el mensaje, o {@code null} si se agotó el plazo
     */
    Message readWithin(int millis) throws IOException {
        socket.setSoTimeout(millis);
        try {
            return read();
        } catch (java.net.SocketTimeoutException e) {
            return null;
        } finally {
            socket.setSoTimeout(8000);
        }
    }

    private Message readRaw(MessageType type) throws IOException {
        while (true) {
            Message message;
            try {
                message = MessageCodec.read(in);
            } catch (ProtocolException e) {
                throw new IllegalStateException("el servidor mandó un mensaje inválido", e);
            }
            if (message == null) {
                throw new IllegalStateException("el servidor cerró antes de " + type);
            }
            if (message.type() == type) {
                return message;
            }
            skipped.add(message);
        }
    }

    /** @return los mensajes leídos de camino a un {@link #readUntil(MessageType)}. */
    List<Message> skipped() {
        return skipped;
    }

    @Override
    public void close() {
        try {
            socket.close();
        } catch (IOException ignored) {
            // cerrar en el test: no hay nada que hacer
        }
    }
}
