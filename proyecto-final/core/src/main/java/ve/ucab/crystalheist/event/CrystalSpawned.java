package ve.ucab.crystalheist.event;

/**
 * Un cristal nació del Núcleo de Energía (doc 02 §6, RF-10). La posición
 * viaja en el snapshot; el evento dispara el efecto de aparición en el
 * cliente.
 *
 * @param crystalId id del cristal generado
 */
public record CrystalSpawned(int crystalId) implements GameEvent {
}
