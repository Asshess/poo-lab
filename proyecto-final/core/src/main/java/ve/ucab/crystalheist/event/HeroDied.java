package ve.ucab.crystalheist.event;

/**
 * Un héroe murió (doc 02 §6, RF-14/17, fase 2 de F3): su inventario se
 * derrama como cristales sueltos en el sitio y arranca la cuenta de
 * respawn. El cliente lo convierte en sonido y en el efecto de muerte.
 *
 * @param heroId id del héroe que murió
 */
public record HeroDied(int heroId) implements GameEvent {
}