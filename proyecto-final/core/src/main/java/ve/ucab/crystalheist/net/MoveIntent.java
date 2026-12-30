package ve.ucab.crystalheist.net;

/**
 * Intención de movimiento del jugador local: el servidor decide velocidad,
 * colisiones y muros (regla 1 de {@code AGENTS.md}: el cliente envía
 * intenciones, el servidor decide).
 *
 * <p>{@code mask} es un bitmask de las 4 direcciones cardinales presionadas:
 * bit 0 = NORTE, bit 1 = ESTE, bit 2 = SUR, bit 3 = OESTE.
 * {@code sequence} es el número de secuencia del jugador, usado por el
 * cliente para reconciliar su predicción local cuando llega el snapshot
 * (doc 04 §5).</p>
 *
 * @param mask bitmask de direcciones cardinales (0 = sin movimiento)
 * @param sequence número de secuencia de esta intención
 */
public record MoveIntent(int mask, int sequence) implements Message {

    public static final int NORTH_BIT = 1 << 0;
    public static final int EAST_BIT = 1 << 1;
    public static final int SOUTH_BIT = 1 << 2;
    public static final int WEST_BIT = 1 << 3;

    /** Tipo de mensaje: {@link MessageType#MOVE_INTENT}. */
    @Override
    public MessageType type() {
        return MessageType.MOVE_INTENT;
    }
}
