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

    /**
     * {@code CrystalSpawned} → evento de red. No lleva payload: la posición
     * del cristal viaja en el {@code Snapshot}; este evento solo dispara el
     * efecto de aparición.
     */
    public static GameEventMsg crystalSpawned() {
        return new GameEventMsg(EventKind.CRYSTAL_SPAWNED, 0, 0, null, 0, 0);
    }

    /**
     * {@code CrystalPicked} → evento de red: {@code heroId} es quien recogió.
     */
    public static GameEventMsg crystalPicked(int heroId) {
        return new GameEventMsg(EventKind.CRYSTAL_PICKED, heroId, 0, null, 0, 0);
    }

    /**
     * {@code HeroDied} → evento de red (F3 fase 2): el derrame viaja en el
     * {@code Snapshot} (los cristales reaparecen sueltos en el sitio).
     */
    public static GameEventMsg heroDied(int heroId) {
        return new GameEventMsg(EventKind.HERO_DIED, heroId, 0, null, 0, 0);
    }

    /** {@code HeroRespawned} → evento de red (F3 fase 2). */
    public static GameEventMsg heroRespawned(int heroId) {
        return new GameEventMsg(EventKind.HERO_RESPAWNED, heroId, 0, null, 0, 0);
    }

    /**
     * {@code CrystalDropped} → evento de red (F3 fase 2): {@code heroId} es
     * el portador que murió; la posición del cristal derramado viaja en el
     * {@code Snapshot}.
     */
    public static GameEventMsg crystalDropped(int heroId) {
        return new GameEventMsg(EventKind.CRYSTAL_DROPPED, heroId, 0, null, 0, 0);
    }

    /**
     * {@code CrystalDeposited} → evento de red (F3 fase 2): {@code heroId}
     * es quien depositó. El número de cristales no viaja aquí: el cliente
     * lo deduce del contador {@code deposited} del {@code Snapshot}.
     */
    public static GameEventMsg crystalDeposited(int heroId) {
        return new GameEventMsg(EventKind.CRYSTAL_DEPOSITED, heroId, 0, null, 0, 0);
    }

    @Override
    public MessageType type() {
        return MessageType.GAME_EVENT;
    }
}
