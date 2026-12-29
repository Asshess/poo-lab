package ve.ucab.crystalheist.event;

/**
 * Un barril explosivo detonó (F4 M6, doc 16 §M6): la casilla {@code (col,
 * row)} era un {@link ve.ucab.crystalheist.map.ExplosiveBarrel} y explotó
 * —{@value ve.ucab.crystalheist.rules.GameConfig#BARREL_DAMAGE} de daño en
 * radio {@value ve.ucab.crystalheist.rules.GameConfig#BARREL_RADIUS},
 * cadena a los barriles vecinos y ruido radio 10—.
 *
 * <p>El {@link ve.ucab.crystalheist.World} lo emite al detoner; el servidor
 * lo traduce a {@link ve.ucab.crystalheist.net.GameEventMsg#barrelExploded}
 * (evento V6 ya en el protocolo) para que el cliente dibuje la explosión y
 * suene el SFX.</p>
 *
 * @param col columna de la casilla del barril
 * @param row fila de la casilla del barril
 */
public record BarrelExploded(int col, int row) implements GameEvent {
}