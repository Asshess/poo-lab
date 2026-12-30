package ve.ucab.crystalheist.event;

/**
 * Un héroe depositó cristales en su Zona de Escape (doc 02 §6, RF-11, fase
 * 2 de F3): los cristales salen del mapa y suman al puntaje
 * {@code deposited} del jugador. El cliente lo convierte en el sonido del
 * depósito; el contador viaja en el {@code Snapshot}.
 *
 * @param heroId id del héroe que depositó
 * @param count  cuántos cristales depositó en este depósito
 */
public record CrystalDeposited(int heroId, int count) implements GameEvent {
}