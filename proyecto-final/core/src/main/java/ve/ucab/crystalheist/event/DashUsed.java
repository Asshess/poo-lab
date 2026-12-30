package ve.ucab.crystalheist.event;

/**
 * Esquiva ejecutada (F4 M9, doc 16 §M9): el héroe hizo el salto corto. Lo
 * emite el {@link ve.ucab.crystalheist.World} cuando {@code Hero.tryDash}
 * valida el cooldown y arranca el salto; el servidor lo convierte en
 * {@code GameEventMsg.dashUsed(heroId)} para que el cliente suene el SFX y
 * pinte el polvo (solo display: la posición la manda el snapshot).
 *
 * @param heroId héroe que esquivó
 */
public record DashUsed(int heroId) implements GameEvent {
}