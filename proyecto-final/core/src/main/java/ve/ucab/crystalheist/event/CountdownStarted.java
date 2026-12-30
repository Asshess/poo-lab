package ve.ucab.crystalheist.event;

/**
 * Arrancó la cuenta regresiva final (F3 fase 5, RF-22): un héroe
 * depositó {@link ve.ucab.crystalheist.rules.GameConfig#CRYSTALS_TO_WIN}
 * cristales en su Zona de Escape y debe conservarlos
 * {@link ve.ucab.crystalheist.rules.GameConfig#FINAL_COUNTDOWN_SECONDS}
 * segundos. La cuenta es visible para todos (el evento viaja a todos los
 * clientes); si un rival roba en la zona y el total baja de 10, llega
 * {@link CountdownCancelled} y la cuenta se cancela.
 *
 * @param leaderId héroe líder: el dueño de la bóveda bajo cuenta
 */
public record CountdownStarted(int leaderId) implements GameEvent {
}