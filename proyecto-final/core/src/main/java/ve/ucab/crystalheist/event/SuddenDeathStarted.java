package ve.ucab.crystalheist.event;

/**
 * Arrancó la muerte súbita (F3 fase 6; ambigüedad 3 de {@code 01} §3): el
 * límite global {@link ve.ucab.crystalheist.rules.GameConfig#MATCH_SECONDS}
 * terminó con empate en la cabeza de depositados y la partida entra en la
 * prórroga de {@link ve.ucab.crystalheist.rules.GameConfig#SUDDEN_DEATH_SECONDS}
 * segundos. El primer depósito que supere la línea base gana; vencida la
 * prórroga sin depósitos, la partida termina sin ganador.
 *
 * <p>Sin payload: es un estado global de la partida, no de un héroe, y la
 * duración la conoce {@code GameConfig} en los dos extremos (mismo criterio
 * que {@link CrystalSpawned}). El cliente muestra el banner con reloj local
 * (solo display): la prórroga la lleva el servidor y el {@code MatchEnd}
 * llega cuando de verdad termina.</p>
 */
public record SuddenDeathStarted() implements GameEvent {
}