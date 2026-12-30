package ve.ucab.crystalheist.event;

/**
 * Un cristal quedó suelto en el mapa porque su portador murió y el
 * inventario se derramó (doc 02 §6, RF-14, fase 2 de F3): el cristal
 * reubica en el sitio de la muerte y cualquiera puede recogerlo. La
 * posición viaja en el {@code Snapshot}; el cliente lo convierte en el
 * sonido del derrame.
 *
 * @param crystalId id del cristal derramado
 * @param heroId    id del héroe que lo llevaba cuando murió
 */
public record CrystalDropped(int crystalId, int heroId) implements GameEvent {
}