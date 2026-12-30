package ve.ucab.crystalheist.event;

/**
 * La cuenta regresiva final se canceló (F3 fase 5, RF-22): un rival que
 * entró a la Zona de Escape del líder robó cristales en la bóveda
 * (1 cada {@link ve.ucab.crystalheist.rules.GameConfig#STEAL_SECONDS} s)
 * y el total del líder bajó de
 * {@link ve.ucab.crystalheist.rules.GameConfig#CRYSTALS_TO_WIN}.
 *
 * @param stealerId rival que robó el cristal que canceló la cuenta
 */
public record CountdownCancelled(int stealerId) implements GameEvent {
}