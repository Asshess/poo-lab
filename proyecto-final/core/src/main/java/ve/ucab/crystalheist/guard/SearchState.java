package ve.ucab.crystalheist.guard;

import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Estado {@link GuardStateType#SEARCH} (05 §2, el «toque extra» que evita
 * que el guardia «olvide» al jugador al instante): va a la última posición
 * conocida a {@value GameConfig#GUARD_SEARCH_SPEED} casillas/s y, al
 * llegar, gira mirando (barrido de 1/4 de vuelta cada
 * {@value GameConfig#GUARD_SEARCH_ROTATE_SECONDS}).
 *
 * <p>Transiciones: detecta de nuevo → {@link ChaseState} (con
 * {@code GuardAlerted}); 3 s sin verlo ({@value
 * GameConfig#GUARD_SEARCH_TIMEOUT_SECONDS}) → {@link PatrolState}.</p>
 */
public final class SearchState implements GuardState {

    /** Instancia única: el estado no lleva datos (todo vive en el guardia). */
    public static final SearchState INSTANCE = new SearchState();

    private SearchState() {
    }

    @Override
    public GuardStateType type() {
        return GuardStateType.SEARCH;
    }

    @Override
    public void update(Guard guard, World world, float dt) {
        Hero target = VisionSensor.pickTarget(guard, world.heroes(), world);
        if (target != null) {
            guard.startChase(target, world);
            return;
        }
        guard.addSecondsWithoutSight(dt);
        if (guard.secondsWithoutSight() >= GameConfig.GUARD_SEARCH_TIMEOUT_SECONDS) {
            guard.setState(PatrolState.INSTANCE);
            guard.setSecondsWithoutSight(0f);
            guard.invalidatePath();
            return;
        }
        Vec2 last = guard.lastKnownTarget();
        if (last == null) {
            guard.rotateFacing(dt); // degenerado: sin objetivo conocido, barrer
            return;
        }
        guard.repath(world, (int) Math.floor(last.x()),
                (int) Math.floor(last.y()), dt);
        if (guard.followPath(GameConfig.GUARD_SEARCH_SPEED, dt, world)) {
            guard.rotateFacing(dt); // llegó: «gira mirando» (05 §2)
        }
    }
}