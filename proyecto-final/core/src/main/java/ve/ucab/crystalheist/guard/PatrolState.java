package ve.ucab.crystalheist.guard;

import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Estado {@link GuardStateType#PATROL} (05 §2): el guardia recorre los
 * waypoints de su ruta a {@value GameConfig#GUARD_PATROL_SPEED} casillas/s,
 * saltando de waypoint a waypoint con A*. Si detecta un héroe
 * ({@link VisionSensor}) pasa a {@link ChaseState} y emite
 * {@code GuardAlerted}.
 *
 * <p>Si la ruta a un waypoint se vuelve imposible (un muro artificial la
 * cerró —aunque la validación 3.9 lo impide—), el guardia espera y
 * reintenta en el próximo recálculo en vez de atascarse.</p>
 */
public final class PatrolState implements GuardState {

    /** Instancia única: el estado no lleva datos (todo vive en el guardia). */
    public static final PatrolState INSTANCE = new PatrolState();

    private PatrolState() {
    }

    /** @return {@link GuardStateType#PATROL}: el guardia patrulla su ruta. */
    @Override
    public GuardStateType type() {
        return GuardStateType.PATROL;
    }

    /**
     * Recorre los waypoints de su ruta con A*; si detecta un héroe pasa a
     * {@link ChaseState}. Si la ruta se vuelve imposible, espera y reintenta en
     * el próximo recálculo en vez de atascarse.
     *
     * @param guard guardia que ejecuta el estado
     * @param world mundo de la partida
     * @param dt duración del tick en segundos
     */
    @Override
    public void update(Guard guard, World world, float dt) {
        Hero target = guard.detectTarget(world);
        if (target != null) {
            guard.startChase(target, world);
            return;
        }
        Vec2 waypoint = guard.route().waypointAt(guard.waypointIndex());
        if (waypoint == null) {
            return; // ruta degenerada (mapa sin candidatas): el guardia espera
        }
        guard.repath(world, (int) Math.floor(waypoint.x()),
                (int) Math.floor(waypoint.y()), dt);
        if (guard.followPath(GameConfig.GUARD_PATROL_SPEED, dt, world)) {
            guard.advanceWaypoint(); // waypoint alcanzado: el siguiente (ciclo)
            guard.invalidatePath();  // fuerza el recálculo hacia él
        }
    }
}