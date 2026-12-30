package ve.ucab.crystalheist.event;

/**
 * Un bonus apareció en el mapa (RF-18: lo suelta un bloque roto). La
 * posición viaja en el {@code Snapshot} (lista {@code bonuses[]}); este
 * evento solo dispara el efecto de aparición en el cliente.
 *
 * @param bonusId   id del bonus creado
 * @param bonusType código de tipo ({@code 0..3}, ver {@link ve.ucab.crystalheist.item.Bonus})
 */
public record BonusSpawned(int bonusId, int bonusType) implements GameEvent {
}