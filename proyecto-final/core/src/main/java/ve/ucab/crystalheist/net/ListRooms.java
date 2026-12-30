package ve.ucab.crystalheist.net;

/**
 * Pedir la lista de salas públicas (F3 fase 7, doc 15 §6): el cliente la
 * refresca cada ~3 s desde la pantalla de salas. Sin payload; la respuesta
 * es un {@link RoomList}.
 */
public record ListRooms() implements Message {

    /** Instancia única (el mensaje no tiene payload). */
    public static final ListRooms INSTANCE = new ListRooms();

    /** Tipo de mensaje: {@link MessageType#LIST_ROOMS}. */
    @Override
    public MessageType type() {
        return MessageType.LIST_ROOMS;
    }
}