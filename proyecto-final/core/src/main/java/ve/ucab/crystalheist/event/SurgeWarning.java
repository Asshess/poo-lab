package ve.ucab.crystalheist.event;

/**
 * Aviso previo de la sobrecarga del Núcleo (F4 M2, doc 16 §M2): faltan
 * {@code seconds} segundos para la ráfaga de cristales. El
 * {@link ve.ucab.crystalheist.map.EnergyCore} lo emite una vez por
 * sobrecarga, cuando el interruptor {@code surge} de
 * {@link ve.ucab.crystalheist.rules.Features} está encendido.
 *
 * <p>Solo display en el cliente (banner + luz roja pulsante; la sirena la
 * pone {@code SfxMap}): la decisión de ir o no al Núcleo es del jugador —
 * «durante el aviso, elegir ir o no ir es la decisión» (doc 16 §M2).</p>
 *
 * @param seconds segundos restantes para la sobrecarga
 */
public record SurgeWarning(int seconds) implements GameEvent {
}