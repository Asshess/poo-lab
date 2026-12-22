package ve.ucab.crystalheist.net;

import ve.ucab.crystalheist.ability.AbilityType;

/**
 * Evento de juego para efectos y sonido en el cliente (catálogo del doc 02
 * §6). El servidor lo convierte desde los {@code GameEvent} que emite el
 * {@code World} en cada tick.
 *
 * <p>El payload depende de {@link #kind}: los campos que no usa un tipo van
 * a 0 / {@code null}. Construir un evento con los factores estáticos
 * documenta qué campo aplica a cada tipo.</p>
 *
 * @param kind tipo de evento
 * @param heroId héroe afectado (0 si no aplica)
 * @param damage daño recibido (solo {@link EventKind#HERO_DAMAGED})
 * @param ability habilidad activada (solo {@link EventKind#ABILITY_USED})
 * @param col columna afectada (solo {@link EventKind#BLOCK_DESTROYED} y
 *            {@link EventKind#WALL_REJECTED})
 * @param row fila afectada (solo {@link EventKind#BLOCK_DESTROYED} y
 *            {@link EventKind#WALL_REJECTED})
 */
public record GameEventMsg(EventKind kind, int heroId, int damage,
                           AbilityType ability, int col, int row) implements Message {

    public GameEventMsg {
        if (kind == null) {
            throw new NullPointerException("kind no puede ser null");
        }
    }

    /** {@code HeroDamaged} → evento de red. */
    public static GameEventMsg heroDamaged(int heroId, int damage) {
        return new GameEventMsg(EventKind.HERO_DAMAGED, heroId, damage, null, 0, 0);
    }

    /** {@code AbilityUsed} → evento de red. */
    public static GameEventMsg abilityUsed(int heroId, AbilityType ability) {
        return new GameEventMsg(EventKind.ABILITY_USED, heroId, 0, ability, 0, 0);
    }

    /** {@code BlockDestroyed} → evento de red. */
    public static GameEventMsg blockDestroyed(int col, int row) {
        return new GameEventMsg(EventKind.BLOCK_DESTROYED, 0, 0, null, col, row);
    }

    /** {@code WallRejected} → evento de red. */
    public static GameEventMsg wallRejected(int heroId, int col, int row) {
        return new GameEventMsg(EventKind.WALL_REJECTED, heroId, 0, null, col, row);
    }

    @Override
    public MessageType type() {
        return MessageType.GAME_EVENT;
    }
}
