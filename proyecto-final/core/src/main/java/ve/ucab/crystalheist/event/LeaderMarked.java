package ve.ucab.crystalheist.event;

/**
 * Un héroe quedó marcado como líder (F4 M4, doc 16 §M4): tiene el mayor
 * total (depositados + unidades de peso cargadas) por encima de
 * {@link ve.ucab.crystalheist.rules.GameConfig#LEADER_MARK_TOTAL}. Los
 * demás ven una flecha pulsante en el borde hacia él y él el ícono
 * «Marcado»; es el contrapeso natural a que el líder se escape.
 *
 * <p>Si la marca cambia de manos, un {@code LeaderMarked} nuevo reemplaza
 * al anterior en el cliente (sobrescribe el id guardado); la marca se
 * cancela con {@link LeaderCleared} cuando el líder baja del umbral o se
 * queda sin rivales que cumplirlo. Solo lo emite el {@code World} con el
 * flag {@code leaderMark} prendido.</p>
 *
 * @param heroId id del héroe marcado como líder
 */
public record LeaderMarked(int heroId) implements GameEvent {
}