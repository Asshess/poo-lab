package ve.ucab.crystalheist.event;

/**
 * Un héroe recogió un cristal suelto (doc 02 §6, RF-11): el cliente lo
 * convierte en sonido y en el destello de recogida.
 *
 * @param crystalId id del cristal recogido
 * @param heroId    id del héroe que lo recogió
 */
public record CrystalPicked(int crystalId, int heroId) implements GameEvent {
}
