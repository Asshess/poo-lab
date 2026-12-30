package ve.ucab.crystalheist.guard;

import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.event.GuardLostTarget;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Estado {@link GuardStateType#CHASE} (05 §2, RF-09): el guardia persigue
 * al héroe detectado a {@value GameConfig#GUARD_CHASE_SPEED} casillas/s
 * (más rápido que la patrulla —«incrementando su velocidad para colisionar
 * con él y causarle daño», dice el PDF) y lo daña al colisionar con el
 * cooldown de golpe de 1 s ({@link Guard#tryContactDamage}).
 *
 * <p>La detección se verifica <b>cada tick</b> (fix de 05 §6: si el
 * camuflaje se activó a mitad de persecución, el objetivo se limpia y el
 * guardia no persigue a un fantasma). Si pierde de vista al héroe 1 s pasa
 * a {@link SearchState} y emite {@code GuardLostTarget}; mientras tanto
 * sigue moviéndose hacia la última posición conocida.</p>
 *
 * <p>Nota de contradicción: 01 §4.5 dice «3 s sin verlo» para entrar en
 * Búsqueda; manda 05 §2 (doc canónico de guardias): aquí son
 * {@value GameConfig#GUARD_LOSE_SIGHT_SECONDS} = 1 s. Ver
 * {@code docs/decisiones.md}.</p>
 */
public final class ChaseState implements GuardState {

    /** Instancia única: el estado no lleva datos (todo vive en el guardia). */
    public static final ChaseState INSTANCE = new ChaseState();

    private ChaseState() {
    }

    /** @return {@link GuardStateType#CHASE}: el guardia persigue al héroe. */
    @Override
    public GuardStateType type() {
        return GuardStateType.CHASE;
    }

    /**
     * Persigue al héroe detectado (A* throttled + daño al colisionar). Sin
     * objetivo a la vista, avanza hacia la última posición conocida y, tras
     * {@value GameConfig#GUARD_LOSE_SIGHT_SECONDS} s, pasa a
     * {@link SearchState} emitiendo {@code GuardLostTarget}.
     *
     * @param guard guardia que ejecuta el estado
     * @param world mundo de la partida
     * @param dt duración del tick en segundos
     */
    @Override
    public void update(Guard guard, World world, float dt) {
        Hero target = guard.detectTarget(world);
        if (target != null) {
            guard.setLastKnownTarget(target.position());
            guard.setSecondsWithoutSight(0f);
            moveTo(guard, world, dt, target.position());
            guard.tryContactDamage(world);
            return;
        }
        // Sin objetivo a la vista: la cuenta corre y el guardia conserva
        // el ímpetu hacia la última posición conocida.
        guard.addSecondsWithoutSight(dt);
        Vec2 last = guard.lastKnownTarget();
        if (last != null) {
            moveTo(guard, world, dt, last);
        }
        if (guard.secondsWithoutSight() >= GameConfig.GUARD_LOSE_SIGHT_SECONDS) {
            guard.setState(SearchState.INSTANCE);
            guard.setSecondsWithoutSight(0f);
            guard.invalidatePath();
            world.emitEvent(new GuardLostTarget(guard.id()));
        }
    }

    /** Repath throttled + seguimiento de ruta a velocidad de persecución. */
    private static void moveTo(Guard guard, World world, float dt, Vec2 objective) {
        guard.repath(world, (int) Math.floor(objective.x()),
                (int) Math.floor(objective.y()), dt);
        guard.followPath(guard.chaseSpeed(), dt, world);
    }
}