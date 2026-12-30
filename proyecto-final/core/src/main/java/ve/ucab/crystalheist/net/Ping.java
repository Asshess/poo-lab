package ve.ucab.crystalheist.net;

/**
 * Medición de latencia: el cliente lo envía cada 2 s y el servidor
 * responde con {@link Pong}. Si el servidor no ve nada en 10 s, cierra la
 * conexión (doc 15 §7).
 *
 * @param timestamp marca de tiempo del cliente (ms)
 */
public record Ping(long timestamp) implements Message {

    /** Tipo de mensaje: {@link MessageType#PING}. */
    @Override
    public MessageType type() {
        return MessageType.PING;
    }
}
