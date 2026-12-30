package ve.ucab.crystalheist.net;

/**
 * Marcar listo / no listo en el lobby (RF-05: los 3 listos inician la
 * cuenta regresiva).
 *
 * @param ready el nuevo estado de listo
 */
public record ReadyToggle(boolean ready) implements Message {

    /** Tipo de mensaje: {@link MessageType#READY_TOGGLE}. */
    @Override
    public MessageType type() {
        return MessageType.READY_TOGGLE;
    }
}
