package ve.ucab.crystalheist.net;

import java.util.List;
import ve.ucab.crystalheist.ability.AbilityType;

/**
 * Evento de juego para efectos y sonido en el cliente (catálogo del doc 02
 * §6). El servidor lo convierte desde los {@code GameEvent} que emite el
 * {@code World} en cada tick.
 *
 * <p>El payload depende de {@link #kind}: los campos que no usa un tipo van
 * a 0 / {@code null} / {@code -1}. Construir un evento con los factores
 * estáticos documenta qué campo aplica a cada tipo.</p>
 *
 * <p>El contrato V6 (F4 fase 5, doc {@code 16} §6) añadió {@code
 * bonusType}, {@code radius}, {@code seconds}, {@code source} y {@code
 * awards} para los eventos de las mecánicas M1-M9 y las variantes de SFX
 * por tipo de bonus. Los ocho tipos nuevos los emite el servidor desde la
 * fase de F4 que implementa cada mecánica; aquí ya viajan definidos para
 * que el bump de versión sea único.</p>
 *
 * @param kind tipo de evento
 * @param heroId héroe afectado (0 si no aplica)
 * @param guardId guardia afectado (solo {@link EventKind#GUARD_ALERTED} y
 *                {@link EventKind#GUARD_LOST_TARGET}; 0 en el resto)
 * @param damage daño recibido (solo {@link EventKind#HERO_DAMAGED})
 * @param ability habilidad activada (solo {@link EventKind#ABILITY_USED})
 * @param col columna afectada (solo {@link EventKind#BLOCK_DESTROYED},
 *            {@link EventKind#WALL_REJECTED}, {@link EventKind#WALL_PLACED},
 *            {@link EventKind#TRAP_PLACED}, {@link EventKind#TRAP_EXPLODED},
 *            {@link EventKind#NOISE_EMITTED} y {@link
 *            EventKind#BARREL_EXPLODED})
 * @param row fila afectada (mismos tipos que {@code col})
 * @param bonusType código de tipo del bonus (solo {@link
 *            EventKind#BONUS_PICKED} y {@link EventKind#BONUS_SPAWNED};
 *            0..3 ver {@link ve.ucab.crystalheist.item.Bonus}, -1 en el
 *            resto)
 * @param radius radio del ruido en casillas (solo {@link
 *            EventKind#NOISE_EMITTED})
 * @param seconds segundos restantes del aviso (solo {@link
 *            EventKind#SURGE_WARNING})
 * @param source fuente del ruido (solo {@link EventKind#NOISE_EMITTED}): 1
 *               disparo primario, 2 perforante, 3 embestida, 4 trampa, 5
 *               bloque (doc 16 §M1); 0 en el resto
 * @param awards premios calculados (solo {@link EventKind#AWARDS_COMPUTED};
 *               {@code null} en el resto)
 */
public record GameEventMsg(EventKind kind, int heroId, int guardId, int damage,
                           AbilityType ability, int col, int row,
                           int bonusType, int radius, int seconds, int source,
                           List<Award> awards) implements Message {

    public GameEventMsg {
        if (kind == null) {
            throw new NullPointerException("kind no puede ser null");
        }
        awards = awards == null ? null : List.copyOf(awards);
    }

    /** {@code HeroDamaged} → evento de red. */
    public static GameEventMsg heroDamaged(int heroId, int damage) {
        return simple(EventKind.HERO_DAMAGED, heroId, 0, damage);
    }

    /** {@code AbilityUsed} → evento de red. */
    public static GameEventMsg abilityUsed(int heroId, AbilityType ability) {
        return new GameEventMsg(EventKind.ABILITY_USED, heroId, 0, 0, ability, 0, 0,
                NO_BONUS, 0, 0, 0, null);
    }

    /** {@code BlockDestroyed} → evento de red. */
    public static GameEventMsg blockDestroyed(int col, int row) {
        return new GameEventMsg(EventKind.BLOCK_DESTROYED, 0, 0, 0, null, col, row,
                NO_BONUS, 0, 0, 0, null);
    }

    /** {@code WallRejected} → evento de red. */
    public static GameEventMsg wallRejected(int heroId, int col, int row) {
        return new GameEventMsg(EventKind.WALL_REJECTED, heroId, 0, 0, null, col, row,
                NO_BONUS, 0, 0, 0, null);
    }

    /**
     * {@code WallPlaced} → evento de red (F3 fase 3): {@code heroId} es el
     * Saboteador y {@code col}/{@code row} la casilla del muro; el cliente la
     * marca en su retícula local (dibujo y predicción).
     */
    public static GameEventMsg wallPlaced(int heroId, int col, int row) {
        return new GameEventMsg(EventKind.WALL_PLACED, heroId, 0, 0, null, col, row,
                NO_BONUS, 0, 0, 0, null);
    }

    /**
     * {@code CrystalSpawned} → evento de red. No lleva payload: la posición
     * del cristal viaja en el {@code Snapshot}; este evento solo dispara el
     * efecto de aparición.
     */
    public static GameEventMsg crystalSpawned() {
        return bare(EventKind.CRYSTAL_SPAWNED);
    }

    /**
     * {@code CrystalPicked} → evento de red: {@code heroId} es quien recogió.
     */
    public static GameEventMsg crystalPicked(int heroId) {
        return simple(EventKind.CRYSTAL_PICKED, heroId, 0, 0);
    }

    /**
     * {@code HeroDied} → evento de red (F3 fase 2): el derrame viaja en el
     * {@code Snapshot} (los cristales reaparecen sueltos en el sitio).
     */
    public static GameEventMsg heroDied(int heroId) {
        return simple(EventKind.HERO_DIED, heroId, 0, 0);
    }

    /** {@code HeroRespawned} → evento de red (F3 fase 2). */
    public static GameEventMsg heroRespawned(int heroId) {
        return simple(EventKind.HERO_RESPAWNED, heroId, 0, 0);
    }

    /**
     * {@code CrystalDropped} → evento de red (F3 fase 2): {@code heroId} es
     * el portador que murió; la posición del cristal derramado viaja en el
     * {@code Snapshot}.
     */
    public static GameEventMsg crystalDropped(int heroId) {
        return simple(EventKind.CRYSTAL_DROPPED, heroId, 0, 0);
    }

    /**
     * {@code CrystalDeposited} → evento de red (F3 fase 2): {@code heroId}
     * es quien depositó. El número de cristales no viaja aquí: el cliente
     * lo deduce del contador {@code deposited} del {@code Snapshot}.
     */
    public static GameEventMsg crystalDeposited(int heroId) {
        return simple(EventKind.CRYSTAL_DEPOSITED, heroId, 0, 0);
    }

    /**
     * {@code GuardAlerted} → evento de red (F3 fase 3): {@code guardId} es el
     * guardia que detectó y {@code heroId} el héroe detectado. El cliente lo
     * convierte en el signo «!» sobre el guardia (F4).
     */
    public static GameEventMsg guardAlerted(int guardId, int heroId) {
        return new GameEventMsg(EventKind.GUARD_ALERTED, heroId, guardId, 0, null, 0, 0,
                NO_BONUS, 0, 0, 0, null);
    }

    /**
     * {@code GuardLostTarget} → evento de red (F3 fase 3): el cliente lo
     * convierte en el signo «?» sobre el guardia (F4).
     */
    public static GameEventMsg guardLostTarget(int guardId) {
        return new GameEventMsg(EventKind.GUARD_LOST_TARGET, 0, guardId, 0, null, 0, 0,
                NO_BONUS, 0, 0, 0, null);
    }

    /**
     * {@code TrapPlaced} → evento de red (F3 fase 3): {@code heroId} es el
     * Saboteador dueño y {@code col}/{@code row} la casilla de la trampa.
     */
    public static GameEventMsg trapPlaced(int heroId, int col, int row) {
        return new GameEventMsg(EventKind.TRAP_PLACED, heroId, 0, 0, null, col, row,
                NO_BONUS, 0, 0, 0, null);
    }

    /**
     * {@code TrapExploded} → evento de red (F3 fase 3): la casilla de la
     * explosión; el cliente dispara la animación y el daño lo refleja el
     * {@code Snapshot} (los HP de los héroes y guardias).
     */
    public static GameEventMsg trapExploded(int col, int row) {
        return new GameEventMsg(EventKind.TRAP_EXPLODED, 0, 0, 0, null, col, row,
                NO_BONUS, 0, 0, 0, null);
    }

    /**
     * {@code BonusSpawned} → evento de red (F3 fase 4, RF-18). La posición
     * viaja en el {@code Snapshot} ({@code bonuses[]}); el tipo (V6) permite
     * al cliente elegir el efecto de aparición. El sonido del nacimiento
     * sigue siendo silencioso por diseño (lo marca el snapshot).
     *
     * @param bonusType código de tipo del bonus (0..3)
     */
    public static GameEventMsg bonusSpawned(int bonusType) {
        return new GameEventMsg(EventKind.BONUS_SPAWNED, 0, 0, 0, null, 0, 0,
                bonusType, 0, 0, 0, null);
    }

    /**
     * {@code BonusPicked} → evento de red (F3 fase 4, RF-19): {@code heroId}
     * es quien recogió. Desde el contrato V6 el tipo viaja en el evento
     * ({@code bonusType}) para que el cliente suene la variante de SFX de
     * cada bonus; el efecto en sí lo refleja el {@code Snapshot}
     * ({@code camouflaged}, {@code boosterTicks}, {@code
     * superchargeTicks}).
     *
     * @param heroId héroe que recogió el bonus
     * @param bonusType código de tipo del bonus (0..3)
     */
    public static GameEventMsg bonusPicked(int heroId, int bonusType) {
        return new GameEventMsg(EventKind.BONUS_PICKED, heroId, 0, 0, null, 0, 0,
                bonusType, 0, 0, 0, null);
    }

    /**
     * {@code CountdownStarted} → evento de red (F3 fase 5, RF-22):
     * {@code heroId} es el líder de la cuenta final. La duración no viaja:
     * el cliente cuenta desde {@code GameConfig.FINAL_COUNTDOWN_SECONDS}.
     */
    public static GameEventMsg countdownStarted(int leaderId) {
        return simple(EventKind.COUNTDOWN_STARTED, leaderId, 0, 0);
    }

    /**
     * {@code CountdownCancelled} → evento de red (F3 fase 5, RF-22):
     * {@code heroId} es el rival que robó en la zona del líder y canceló
     * la cuenta.
     */
    public static GameEventMsg countdownCancelled(int stealerId) {
        return simple(EventKind.COUNTDOWN_CANCELLED, stealerId, 0, 0);
    }

    /**
     * {@code SuddenDeathStarted} → evento de red (F3 fase 6; ambig. 3 de
     * {@code 01} §3). Sin payload: la muerte súbita es un estado global de
     * la partida y la duración la conoce {@code GameConfig} en los dos
     * extremos (mismo criterio que {@link #crystalSpawned()}).
     */
    public static GameEventMsg suddenDeath() {
        return bare(EventKind.SUDDEN_DEATH);
    }

    /**
     * {@code NoiseEmitted} → evento de red (F4 M1, doc 16 §6): un ruido
     * sonó en {@code (col, row)} con radio {@code radius} casillas;
     * {@code heroId} es su autor (0 si es del entorno) y {@code source} la
     * fuente (1 disparo, 2 perforante, 3 embestida, 4 trampa, 5 bloque).
     *
     * @param heroId héroe que produjo el ruido (0 = entorno)
     * @param col columna del punto del ruido
     * @param row fila del punto del ruido
     * @param radius radio del ruido en casillas
     * @param source código de la fuente (ver {@code source} arriba)
     */
    public static GameEventMsg noiseEmitted(int heroId, int col, int row,
            int radius, int source) {
        return new GameEventMsg(EventKind.NOISE_EMITTED, heroId, 0, 0, null, col, row,
                NO_BONUS, radius, 0, source, null);
    }

    /**
     * {@code SurgeWarning} → evento de red (F4 M2, doc 16 §6): faltan
     * {@code seconds} para la sobrecarga del Núcleo.
     *
     * @param seconds segundos restantes del aviso
     */
    public static GameEventMsg surgeWarning(int seconds) {
        return new GameEventMsg(EventKind.SURGE_WARNING, 0, 0, 0, null, 0, 0,
                NO_BONUS, 0, seconds, 0, null);
    }

    /** {@code SurgeFired} → evento de red (F4 M2, doc 16 §6): sin payload. */
    public static GameEventMsg surgeFired() {
        return bare(EventKind.SURGE_FIRED);
    }

    /**
     * {@code LeaderMarked} → evento de red (F4 M4, doc 16 §6): {@code
     * heroId} es el héroe marcado como líder.
     *
     * @param heroId héroe marcado
     */
    public static GameEventMsg leaderMarked(int heroId) {
        return simple(EventKind.LEADER_MARKED, heroId, 0, 0);
    }

    /** {@code LeaderCleared} → evento de red (F4 M4, doc 16 §6): sin payload. */
    public static GameEventMsg leaderCleared() {
        return bare(EventKind.LEADER_CLEARED);
    }

    /**
     * {@code BarrelExploded} → evento de red (F4 M6, doc 16 §6): detonó el
     * barril de {@code (col, row)}.
     *
     * @param col columna del barril
     * @param row fila del barril
     */
    public static GameEventMsg barrelExploded(int col, int row) {
        return new GameEventMsg(EventKind.BARREL_EXPLODED, 0, 0, 0, null, col, row,
                NO_BONUS, 0, 0, 0, null);
    }

    /**
     * {@code DashUsed} → evento de red (F4 M9, doc 16 §6): {@code heroId}
     * usó la esquiva.
     *
     * @param heroId héroe que esquivó
     */
    public static GameEventMsg dashUsed(int heroId) {
        return simple(EventKind.DASH_USED, heroId, 0, 0);
    }

    /**
     * {@code AwardsComputed} → evento de red (F4 M8, doc 16 §6): el
     * servidor calculó los premios; {@code awards} lleva uno por jugador.
     *
     * @param awards premios calculados (no nulo; puede ir vacía)
     */
    public static GameEventMsg awardsComputed(List<Award> awards) {
        return new GameEventMsg(EventKind.AWARDS_COMPUTED, 0, 0, 0, null, 0, 0,
                NO_BONUS, 0, 0, 0, awards);
    }

    /** Valor de {@code bonusType} cuando el tipo no aplica (resto de eventos). */
    private static final int NO_BONUS = -1;

    /** Factor para eventos de un solo héroe sin el resto de payload. */
    private static GameEventMsg simple(EventKind kind, int heroId, int guardId,
            int damage) {
        return new GameEventMsg(kind, heroId, guardId, damage, null, 0, 0,
                NO_BONUS, 0, 0, 0, null);
    }

    /** Factor para eventos sin payload alguno. */
    private static GameEventMsg bare(EventKind kind) {
        return new GameEventMsg(kind, 0, 0, 0, null, 0, 0,
                NO_BONUS, 0, 0, 0, null);
    }

    /** Tipo de mensaje: {@link MessageType#GAME_EVENT}. */
    @Override
    public MessageType type() {
        return MessageType.GAME_EVENT;
    }

    /**
     * Premio de fin de partida (F4 M8, doc 16 §M8): el título que el
     * servidor asignó a un jugador por destacar en una categoría.
     *
     * @param heroId héroe (jugador) premiado
     * @param titleCode código del título, en el orden de la tabla del doc
     *                  16 §M8: 0 El Codicioso (peso cargado), 1 El Fantasma
     *                  (camuflaje/sin detectar), 2 El Demoledor (bloques),
     *                  3 El Artificiero (daño con trampas y barriles), 4 El
     *                  Cebo (guardias atraídos), 5 El Superviviente (menos
     *                  muertes)
     */
    public record Award(int heroId, int titleCode) {
    }
}