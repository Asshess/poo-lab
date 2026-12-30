package ve.ucab.crystalheist.event;

/**
 * Un héroe renació en su Spawn Point con HP completo y un breve periodo de
 * invulnerabilidad (doc 02 §6, RF-17, fase 2 de F3). El cliente lo convierte
 * en sonido y en el efecto de aparición.
 *
 * @param heroId id del héroe que renació
 */
public record HeroRespawned(int heroId) implements GameEvent {
}