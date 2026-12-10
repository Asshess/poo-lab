package ve.ucab.crystalheist.event;

/**
 * El muro artificial del Saboteador fue rechazado (decisión 6): la celda
 * queda como estaba.
 */
public record WallRejected(int heroId, int col, int row) implements GameEvent {
}
