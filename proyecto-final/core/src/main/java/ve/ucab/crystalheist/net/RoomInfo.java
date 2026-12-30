package ve.ucab.crystalheist.net;

/**
 * Fila de la lista de salas públicas (F3 fase 7, doc 15 §6): lo que el
 * cliente necesita para decidir si entrar. Las salas en partida se ven pero
 * no se pueden unir (15 §2): el cliente lo deduce de {@code state}.
 *
 * @param code código de la sala (4 letras)
 * @param players jugadores sentados ahora (0–3)
 * @param maxPlayers tope de la sala (3); viaja para que el cliente no lo
 *            asuma (el servidor es quien manda)
 * @param mapStyle estilo de mapa elegido por el anfitrión
 * @param state estado de la sala (OPEN / COUNTDOWN / IN_MATCH / …)
 */
public record RoomInfo(String code, int players, int maxPlayers,
                       MapStyle mapStyle, RoomState state) {

    public RoomInfo {
        if (code == null) {
            throw new NullPointerException("code no puede ser null");
        }
        if (players < 0 || maxPlayers < 1) {
            throw new IllegalArgumentException("jugadores inválidos: " + players + "/" + maxPlayers);
        }
    }

    /** @return true si la sala admite un jugador nuevo ahora mismo. */
    public boolean joinable() {
        return state == RoomState.OPEN && players < maxPlayers;
    }
}