package ve.ucab.crystalheist.net;

/**
 * Crear una sala (F3 fase 7, doc 15 §6): pública (sale en la lista y la usa
 * la partida rápida) o privada (solo con código). Sin anfitrión todavía: el
 * que crea es el primero en llegar y por tanto el anfitrión.
 *
 * <p>Límites (doc 15 §7): una creación cada 5 s por conexión (el exceso
 * recibe {@code DEMASIADAS_SOLICITUDES}) y {@code maxRooms} salas vivas por
 * servidor (al ocupar el tope, {@code SERVIDOR_LLENO}).</p>
 *
 * @param visibility pública o privada
 */
public record CreateRoom(RoomVisibility visibility) implements Message {

    public CreateRoom {
        if (visibility == null) {
            throw new NullPointerException("visibility no puede ser null");
        }
    }

    /** Tipo de mensaje: {@link MessageType#CREATE_ROOM}. */
    @Override
    public MessageType type() {
        return MessageType.CREATE_ROOM;
    }
}