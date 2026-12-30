package ve.ucab.crystalheist.event;

/**
 * La sobrecarga del Núcleo disparó la ráfaga (F4 M2, doc 16 §M2): salieron
 * {@link ve.ucab.crystalheist.rules.GameConfig#SURGE_BURST_CRYSTALS}
 * cristales alrededor del Núcleo (no cuentan para el tope de sueltos) y
 * todos los guardias pasaron a Búsqueda hacia el centro.
 *
 * <p>Sin payload (mismo criterio que {@link SuddenDeathStarted}): es un
 * evento global de la partida; los cristales viajan en el {@code Snapshot}
 * y la reacción de los guardias en sus estados.</p>
 */
public record SurgeFired() implements GameEvent {
}