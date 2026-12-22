package ve.ucab.crystalheist.net;

import java.util.List;

/**
 * Fin de la partida (doc 02 §6: {@code MatchEnded(ganador)}).
 *
 * <p>En F2 está definido y probado pero <b>no se envía</b>: la regla de
 * victoria se implementa en F3. Cuando llegue, el ganador es el primer
 * jugador que deposita 10 cristales y los conserva durante la cuenta
 * regresiva final.</p>
 *
 * @param winnerId id del ganador, o {@code -1} si no hay
 * @param results resultados por jugador
 */
public record MatchEnd(int winnerId, List<PlayerResult> results) implements Message {

    /** Sin ganador. */
    public static final int NO_WINNER = -1;

    public MatchEnd {
        results = List.copyOf(results);
    }

    @Override
    public MessageType type() {
        return MessageType.MATCH_END;
    }

    /**
     * Resultado de un jugador al final de la partida.
     *
     * @param playerId id del jugador
     * @param kills bajas contra rivales
     * @param crystals cristales depositados en su zona
     */
    public record PlayerResult(int playerId, int kills, int crystals) {
    }
}
