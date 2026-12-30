package ve.ucab.crystalheist.client;

import java.io.IOException;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.ProtocolException;

/**
 * Canal de mensajes cliente-servidor (doc 04 §4): el contrato que
 * {@link NetSession} necesita del transporte, para que la máquina de estados
 * se pruebe sin socket real (test con canal falso) y el socket real sea
 * solo {@link ClientSocket}.
 *
 * <p>La lectura es bloqueante: devuelve el siguiente mensaje completo
 * (framing de {@link ve.ucab.crystalheist.net.MessageCodec}) o
 * {@code null} si el canal terminó ordenadamente.</p>
 */
public interface NetConnection extends AutoCloseable {

    /**
     * Lee el siguiente mensaje del canal.
     *
     * @return el mensaje, o {@code null} si el canal se cerró ordenadamente
     * @throws IOException si falla el transporte
     * @throws ProtocolException si el framing es inválido
     */
    Message read() throws IOException, ProtocolException;

    /**
     * Escribe un mensaje con su prefijo de longitud.
     *
     * @throws IOException si falla el transporte o el mensaje excede 64 KB
     */
    void write(Message message) throws IOException;

    /** Cierra el canal (idempotente). */
    void close();
}
