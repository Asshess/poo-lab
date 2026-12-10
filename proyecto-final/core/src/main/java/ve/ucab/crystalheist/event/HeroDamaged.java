package ve.ucab.crystalheist.event;

/**
 * Un héroe recibió daño (doc 02 §6): el cliente lo convierte en sonido y
 * destello.
 */
public record HeroDamaged(int heroId, int damage) implements GameEvent {
}
