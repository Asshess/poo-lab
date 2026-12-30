package ve.ucab.crystalheist.event;

/**
 * Un bloque destructible se rompió (doc 02 §6): la casilla pasó a piso en la
 * retícula del mundo.
 */
public record BlockDestroyed(int col, int row) implements GameEvent {
}
