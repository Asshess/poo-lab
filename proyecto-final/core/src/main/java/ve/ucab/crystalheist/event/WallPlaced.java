package ve.ucab.crystalheist.event;

/**
 * El Saboteador colocó un muro artificial (doc 02 §6, RF-06c, decisión 6).
 * El cliente marca la casilla en su retícula local (dibujo y predicción);
 * su par de rechazo es {@link WallRejected}.
 *
 * @param heroId id del Saboteador dueño del muro
 * @param col    columna de la casilla del muro
 * @param row    fila de la casilla del muro
 */
public record WallPlaced(int heroId, int col, int row) implements GameEvent {
}