package ve.ucab.crystalheist.event;

/**
 * Una trampa explotó: un rival o un guardia entró en su casilla (doc 02
 * §6, RF-16, ambigüedad 4). Daño en radio
 * {@link ve.ucab.crystalheist.rules.GameConfig#TRAP_RADIUS}; el cliente
 * lo convierte en la explosión y su sonido (F4).
 *
 * @param col columna de la casilla de la explosión
 * @param row fila de la casilla de la explosión
 */
public record TrapExploded(int col, int row) implements GameEvent {
}
