package ve.ucab.crystalheist.net;

/**
 * Eco de {@link Ping} para medir latencia.
 *
 * @param timestamp marca de tiempo del cliente, sin modificar
 */
public record Pong(long timestamp) implements Message {

    /** Tipo de mensaje: {@link MessageType#PONG}. */
    @Override
    public MessageType type() {
        return MessageType.PONG;
    }
}
