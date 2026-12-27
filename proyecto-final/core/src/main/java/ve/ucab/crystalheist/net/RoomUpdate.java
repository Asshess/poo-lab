package ve.ucab.crystalheist.net;

import java.util.List;
import ve.ucab.crystalheist.hero.HeroClass;

/**
 * Estado completo del lobby (doc 15 §6): el servidor lo envía a todos los
 * presentes en cada cambio de clase, listo, opciones o entrada/salida.
 * El cliente no asume nada: lo que no llega, no existe.
 *
 * @param code código de la sala
 * @param players jugadores actuales, por slot
 * @param mapStyle estilo de mapa elegido (lo decide el anfitrión)
 * @param mode modo de la partida (lo decide el anfitrión)
 * @param state estado de la sala
 * @param seed semilla del próximo mapa (se muestra en el lobby y es la que
 *             llevará el {@code MatchStart}; fase 4)
 * @param visibility pública o privada (F3 fase 7; el lobby la muestra y la
 *            lista de públicas solo incluye las {@link RoomVisibility#PUBLIC})
 */
public record RoomUpdate(String code, List<RoomPlayer> players, MapStyle mapStyle,
                         GameMode mode, RoomState state, long seed,
                         RoomVisibility visibility) implements Message {

    public RoomUpdate {
        if (code == null) {
            throw new NullPointerException("code no puede ser null");
        }
        if (visibility == null) {
            throw new NullPointerException("visibility no puede ser null");
        }
        players = List.copyOf(players);
    }

    @Override
    public MessageType type() {
        return MessageType.ROOM_UPDATE;
    }

    /**
     * Un puesto de la sala.
     *
     * @param id id del jugador
     * @param name nombre visible
     * @param slot slot (0–2)
     * @param heroClass clase elegida, o {@code null} si aún no eligió
     * @param ready si marcó listo
     * @param isHost si es el anfitrión
     */
    public record RoomPlayer(int id, String name, int slot, HeroClass heroClass,
                             boolean ready, boolean isHost) {

        public RoomPlayer {
            if (name == null) {
                throw new NullPointerException("name no puede ser null");
            }
        }
    }
}
