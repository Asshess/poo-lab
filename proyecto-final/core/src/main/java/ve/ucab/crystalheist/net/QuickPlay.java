package ve.ucab.crystalheist.net;

/**
 * Partida rápida (F3 fase 7, doc 15 §3): el servidor mete al cliente en la
 * sala pública abierta <b>más antigua</b> con puesto libre o, si no hay
 * ninguna, crea una pública y espera. Sin payload.
 *
 * <p>Si el tope de salas del servidor está ocupado, el cliente recibe
 * {@code SERVIDOR_LLENO}. En el servidor de sala única (LAN, {@code
 * maxRooms = 1}) este mensaje vuelve a intentar la entrada en la sala
 * única (útil para un cliente que llegó con la sala llena).</p>
 */
public record QuickPlay() implements Message {

    /** Instancia única (el mensaje no tiene payload). */
    public static final QuickPlay INSTANCE = new QuickPlay();

    /** Tipo de mensaje: {@link MessageType#QUICK_PLAY}. */
    @Override
    public MessageType type() {
        return MessageType.QUICK_PLAY;
    }
}