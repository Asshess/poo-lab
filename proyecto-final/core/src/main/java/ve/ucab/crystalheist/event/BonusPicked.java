package ve.ucab.crystalheist.event;

/**
 * Un héroe recogió un bonus (RF-19): el efecto ya se aplicó en el servidor;
 * el cliente lo refleja con el estado del héroe del {@code Snapshot}
 * (camuflaje, propulsor, supercargador) y el sonido de la recogida.
 *
 * @param heroId    id del héroe que lo recogió
 * @param bonusType código de tipo del bonus recogido ({@code 0..3})
 */
public record BonusPicked(int heroId, int bonusType) implements GameEvent {
}