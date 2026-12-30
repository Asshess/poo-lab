package ve.ucab.crystalheist.net;

/**
 * El cliente entró en la sala (F2: sala única pre-creada, doc 15 §5):
 * al conectar se entra automáticamente, sin protocolo de salas de F3.
 *
 * @param code código de la sala (4 letras, alfabeto sin I ni O)
 * @param hostId id del anfitrión actual
 * @param slot slot del jugador (0–2, por orden de llegada)
 */
public record RoomJoined(String code, int hostId, int slot) implements Message {

    public RoomJoined {
        if (code == null) {
            throw new NullPointerException("code no puede ser null");
        }
    }

    /** Tipo de mensaje: {@link MessageType#ROOM_JOINED}. */
    @Override
    public MessageType type() {
        return MessageType.ROOM_JOINED;
    }
}
