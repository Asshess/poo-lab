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
 * @param guardId guardia afectado (solo {@link EventKind#GUARD_ALERTED} y
 *                {@link EventKind#GUARD_LOST_TARGET}; 0 en el resto)
 * @param damage daño recibido (solo {@link EventKind#HERO_DAMAGED})
 * @param ability habilidad activada (solo {@link EventKind#ABILITY_USED})
 * @param col columna afectada (solo {@link EventKind#BLOCK_DESTROYED},
 *            {@link EventKind#WALL_REJECTED}, {@link EventKind#WALL_PLACED},
 *            {@link EventKind#TRAP_PLACED} y {@link EventKind#TRAP_EXPLODED})
 * @param row fila afectada (mismos tipos que {@code col})
 */
public record GameEventMsg(EventKind kind, int heroId, int guardId, int damage,
                           AbilityType ability, int col, int row) implements Message {

    public GameEventMsg {
        if (kind == null) {
            throw new NullPointerException("kind no puede ser null");
        }
    }

    /** {@code HeroDamaged} → evento de red. */
    public static GameEventMsg heroDamaged(int heroId, int damage) {
        return new GameEventMsg(EventKind.HERO_DAMAGED, heroId, 0, damage, null, 0, 0);
    }

    /** {@code AbilityUsed} → evento de red. */
    public static GameEventMsg abilityUsed(int heroId, AbilityType ability) {
        return new GameEventMsg(EventKind.ABILITY_USED, heroId, 0, 0, ability, 0, 0);
    }

    /** {@code BlockDestroyed} → evento de red. */
    public static GameEventMsg blockDestroyed(int col, int row) {
        return new GameEventMsg(EventKind.BLOCK_DESTROYED, 0, 0, 0, null, col, row);
    }

    /** {@code WallRejected} → evento de red. */
    public static GameEventMsg wallRejected(int heroId, int col, int row) {
        return new GameEventMsg(EventKind.WALL_REJECTED, heroId, 0, 0, null, col, row);
    }

    /**
     * {@code WallPlaced} → evento de red (F3 fase 3): {@code heroId} es el
     * Saboteador y {@code col}/{@code row} la casilla del muro; el cliente la
     * marca en su retícula local (dibujo y predicción).
     */
    public static GameEventMsg wallPlaced(int heroId, int col, int row) {
        return new GameEventMsg(EventKind.WALL_PLACED, heroId, 0, 0, null, col, row);
    }

    /**
     * {@code CrystalSpawned} → evento de red. No lleva payload: la posición
     * del cristal viaja en el {@code Snapshot}; este evento solo dispara el
     * efecto de aparición.
     */
    public static GameEventMsg crystalSpawned() {
        return new GameEventMsg(EventKind.CRYSTAL_SPAWNED, 0, 0, 0, null, 0, 0);
    }

    /**
     * {@code CrystalPicked} → evento de red: {@code heroId} es quien recogió.
     */
    public static GameEventMsg crystalPicked(int heroId) {
        return new GameEventMsg(EventKind.CRYSTAL_PICKED, heroId, 0, 0, null, 0, 0);
    }

    /**
     * {@code HeroDied} → evento de red (F3 fase 2): el derrame viaja en el
     * {@code Snapshot} (los cristales reaparecen sueltos en el sitio).
     */
    public static GameEventMsg heroDied(int heroId) {
        return new GameEventMsg(EventKind.HERO_DIED, heroId, 0, 0, null, 0, 0);
    }

    /** {@code HeroRespawned} → evento de red (F3 fase 2). */
    public static GameEventMsg heroRespawned(int heroId) {
        return new GameEventMsg(EventKind.HERO_RESPAWNED, heroId, 0, 0, null, 0, 0);
    }

    /**
     * {@code CrystalDropped} → evento de red (F3 fase 2): {@code heroId} es
     * el portador que murió; la posición del cristal derramado viaja en el
     * {@code Snapshot}.
     */
    public static GameEventMsg crystalDropped(int heroId) {
        return new GameEventMsg(EventKind.CRYSTAL_DROPPED, heroId, 0, 0, null, 0, 0);
    }

    /**
     * {@code CrystalDeposited} → evento de red (F3 fase 2): {@code heroId}
     * es quien depositó. El número de cristales no viaja aquí: el cliente
     * lo deduce del contador {@code deposited} del {@code Snapshot}.
     */
    public static GameEventMsg crystalDeposited(int heroId) {
        return new GameEventMsg(EventKind.CRYSTAL_DEPOSITED, heroId, 0, 0, null, 0, 0);
    }

    /**
     * {@code GuardAlerted} → evento de red (F3 fase 3): {@code guardId} es el
     * guardia que detectó y {@code heroId} el héroe detectado. El cliente lo
     * convierte en el signo «!» sobre el guardia (F4).
     */
    public static GameEventMsg guardAlerted(int guardId, int heroId) {
        return new GameEventMsg(EventKind.GUARD_ALERTED, heroId, guardId, 0, null, 0, 0);
    }

    /**
     * {@code GuardLostTarget} → evento de red (F3 fase 3): el cliente lo
     * convierte en el signo «?» sobre el guardia (F4).
     */
    public static GameEventMsg guardLostTarget(int guardId) {
        return new GameEventMsg(EventKind.GUARD_LOST_TARGET, 0, guardId, 0, null, 0, 0);
    }

    /**
     * {@code TrapPlaced} → evento de red (F3 fase 3): {@code heroId} es el
     * Saboteador dueño y {@code col}/{@code row} la casilla de la trampa.
     */
    public static GameEventMsg trapPlaced(int heroId, int col, int row) {
        return new GameEventMsg(EventKind.TRAP_PLACED, heroId, 0, 0, null, col, row);
    }

    /**
     * {@code TrapExploded} → evento de red (F3 fase 3): la casilla de la
     * explosión; el cliente dispara la animación y el daño lo refleja el
     * {@code Snapshot} (los HP de los héroes y guardias).
     */
    public static GameEventMsg trapExploded(int col, int row) {
        return new GameEventMsg(EventKind.TRAP_EXPLODED, 0, 0, 0, null, col, row);
    }

    /**
     * {@code BonusSpawned} → evento de red (F3 fase 4, RF-18). Sin payload,
     * mismo criterio que {@link #crystalSpawned()}: la posición y el tipo del
     * bonus viajan en el {@code Snapshot} ({@code bonuses[]}); este evento
     * solo dispara el efecto de aparición en el cliente.
     */
    public static GameEventMsg bonusSpawned() {
        return new GameEventMsg(EventKind.BONUS_SPAWNED, 0, 0, 0, null, 0, 0);
    }

    /**
     * {@code BonusPicked} → evento de red (F3 fase 4, RF-19): {@code heroId}
     * es quien recogió. El tipo y el efecto no viajan aquí: el estado del
     * bonus activo se refleja en el {@code Snapshot} ({@code camouflaged},
     * {@code boosterTicks}, {@code superchargeTicks}) y el cliente lo deduce.
     */
    public static GameEventMsg bonusPicked(int heroId) {
        return new GameEventMsg(EventKind.BONUS_PICKED, heroId, 0, 0, null, 0, 0);
    }

    /**
     * {@code CountdownStarted} → evento de red (F3 fase 5, RF-22):
     * {@code heroId} es el líder de la cuenta final. La duración no viaja:
     * el cliente cuenta desde {@code GameConfig.FINAL_COUNTDOWN_SECONDS}.
     */
    public static GameEventMsg countdownStarted(int leaderId) {
        return new GameEventMsg(EventKind.COUNTDOWN_STARTED, leaderId, 0, 0, null, 0, 0);
    }

    /**
     * {@code CountdownCancelled} → evento de red (F3 fase 5, RF-22):
     * {@code heroId} es el rival que robó en la zona del líder y canceló
     * la cuenta.
     */
    public static GameEventMsg countdownCancelled(int stealerId) {
        return new GameEventMsg(EventKind.COUNTDOWN_CANCELLED, stealerId, 0, 0, null, 0, 0);
    }

    /**
     * {@code SuddenDeathStarted} → evento de red (F3 fase 6; ambig. 3 de
     * {@code 01} §3). Sin payload: la muerte súbita es un estado global de
     * la partida y la duración la conoce {@code GameConfig} en los dos
     * extremos (mismo criterio que {@link #crystalSpawned()}).
     */
    public static GameEventMsg suddenDeath() {
        return new GameEventMsg(EventKind.SUDDEN_DEATH, 0, 0, 0, null, 0, 0);
    }

    @Override
    public MessageType type() {
        return MessageType.GAME_EVENT;
    }
}
