package ve.ucab.crystalheist.event;

/**
 * El Saboteador colocó una trampa explosiva en su casilla (doc 02 §6,
 * RF-06c, ambigüedad 4). El cliente la dibuja y suena la colocación (F4).
 *
 * @param heroId id del Saboteador dueño de la trampa
 * @param col    columna de la casilla colocada
 * @param row    fila de la casilla colocada
 */
public record TrapPlaced(int heroId, int col, int row) implements GameEvent {
}
