package ve.ucab.crystalheist.net;

/**
 * Salir de la sala (lobby) o de la partida (doc 04 §7: en lobby libera el
 * puesto al instante; en partida el héroe queda dormido 30 s y luego sale).
 */
public record Leave() implements Message {

    /** Instancia única (el mensaje no tiene payload). */
    public static final Leave INSTANCE = new Leave();

    /** Tipo de mensaje: {@link MessageType#LEAVE}. */
    @Override
    public MessageType type() {
        return MessageType.LEAVE;
    }
}
