package ve.ucab.crystalheist.event;

/**
 * La marca de líder se canceló (F4 M4, doc 16 §M4): el héroe marcado bajó
 * del umbral {@link ve.ucab.crystalheist.rules.GameConfig#LEADER_MARK_TOTAL}
 * (derramó cristales al morir o depositó y ya no cumple) o se quedó sin
 * nadie que marque. El cliente limpia la flecha pulsante y el ícono
 * «Marcado». Sin payload (mismo criterio que {@link SurgeFired}): es un
 * evento global de la partida.
 *
 * <p>Si la marca pasa a otro héroe en el mismo tick, el {@code World} emite
 * este evento seguido del {@link LeaderMarked} del nuevo líder.</p>
 */
public record LeaderCleared() implements GameEvent {
}