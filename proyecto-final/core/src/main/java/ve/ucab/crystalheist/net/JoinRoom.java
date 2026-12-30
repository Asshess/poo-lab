package ve.ucab.crystalheist.net;

/**
 * Unirse a una sala con su código de 4 letras (F3 fase 7, doc 15 §4): el
 * servidor lo normaliza (mayúsculas y sin espacios) antes de buscar.
 *
 * <p>Respuestas posibles: {@code RoomJoined} (entró), {@code SALA_LLENA}
 * (queda en espera de un puesto), {@code SALA_EN_PARTIDA} (la sala ya
 * empezó; no admite entradas) o {@code SALA_NO_EXISTE} (código inválido o
 * sala cerrada).</p>
 *
 * @param code código de 4 letras (se acepta en minúscula o con espacios)
 */
public record JoinRoom(String code) implements Message {

    public JoinRoom {
        if (code == null) {
            throw new NullPointerException("code no puede ser null");
        }
    }

    /** Tipo de mensaje: {@link MessageType#JOIN_ROOM}. */
    @Override
    public MessageType type() {
        return MessageType.JOIN_ROOM;
    }
}