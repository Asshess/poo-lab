package ve.ucab.crystalheist.net;

import java.util.List;

/**
 * Respuesta a {@link ListRooms} (F3 fase 7, doc 15 §6): las salas públicas
 * del servidor, en orden determinista (creación y, a igualdad, código).
 * Incluye las que están en partida —se ven pero no se unen (15 §2)—; las
 * privadas nunca aparecen.
 *
 * @param rooms salas públicas (puede estar vacía)
 */
public record RoomList(List<RoomInfo> rooms) implements Message {

    public RoomList {
        rooms = List.copyOf(rooms);
    }

    /** Tipo de mensaje: {@link MessageType#ROOM_LIST}. */
    @Override
    public MessageType type() {
        return MessageType.ROOM_LIST;
    }
}