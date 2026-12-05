package ve.ucab.crystalheist.server.spike;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import ve.ucab.crystalheist.net.ProtocolException;

/**
 * Framing binario del spike de red F0: cada mensaje va precedido de su
 * longitud en 4 bytes (big-endian) y el payload es UTF-8.
 *
 * <p>Es el mismo esquema que exigirá el protocolo final (prefijo de
 * longitud, prohibido {@code ObjectOutputStream}, 64 KB por mensaje; ver
 * {@code docs/plan/04}), pero aquí el contenido es texto plano: en F2
 * este framing se mueve a {@code core.net} con mensajes tipados.</p>
 */
public final class SpikeProtocol {

    /** Límite de tamaño por mensaje (64 KB, regla del protocolo). */
    public static final int MAX_MESSAGE_BYTES = 64 * 1024;

    private SpikeProtocol() {
    }

    /**
     * Escribe un mensaje con su prefijo de longitud.
     *
     * @throws ProtocolException si el payload excede 64 KB
     */
    public static void writeFrame(DataOutputStream out, String message)
            throws IOException, ProtocolException {
        byte[] payload = message.getBytes(StandardCharsets.UTF_8);
        if (payload.length > MAX_MESSAGE_BYTES) {
            throw new ProtocolException("mensaje de " + payload.length
                    + " bytes excede el límite de " + MAX_MESSAGE_BYTES);
        }
        out.writeInt(payload.length);
        out.write(payload);
        out.flush();
    }

    /**
     * Lee un mensaje completo.
     *
     * @return el mensaje, o {@code null} si el flujo terminó ordenadamente
     * @throws ProtocolException si la longitud declarada es inválida
     */
    public static String readFrame(DataInputStream in) throws IOException, ProtocolException {
        int length;
        try {
            length = in.readInt();
        } catch (EOFException e) {
            return null;
        }
        if (length < 0 || length > MAX_MESSAGE_BYTES) {
            throw new ProtocolException("longitud inválida: " + length);
        }
        byte[] payload = new byte[length];
        in.readFully(payload);
        return new String(payload, StandardCharsets.UTF_8);
    }
}
