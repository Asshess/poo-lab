package ve.ucab.crystalheist.guard;

import java.util.List;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.event.GuardAlerted;
import ve.ucab.crystalheist.event.HeroDamaged;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Character;
import ve.ucab.crystalheist.model.Rect;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Guardia de seguridad (RF-07…RF-09): IA del servidor que patrulla su
 * ruta, detecta héroes ({@link VisionSensor}), los persigue y los daña al
 * colisionar. Extiende {@link Character} (HP, daño por la puerta única
 * {@code takeDamage}, invulnerabilidad), pero su movimiento lo dicta la
 * {@link GuardState} vigente (patrón State, 05 §2) y su ruta un
 * {@link PathFinder} (A*, 05 §4).
 *
 * <p>El movimiento sigue los fixes de 05 §6: se avanza hacia el
 * <b>centro</b> de la siguiente casilla de la ruta y se da por alcanzada a
 * ±{@value GameConfig#GUARD_ARRIVE_EPSILON} casillas (evita el temblor en
 * las esquinas), con una hitbox algo menor que la casilla
 * ({@value GameConfig#GUARD_SIZE}) para no quedarse pegado a los muros.</p>
 *
 * <p>Cuando un guardia muere (disparos rivales o explosión de trampa,
 * RF-16) no se elimina del juego: el {@link World} arranca su cuenta de
 * {@value GameConfig#GUARD_RESPAWN_SECONDS} segundos y lo reubica en su
 * punto de patrulla ({@link #respawn()}, 05 §5).</p>
 *
 * <p>La clase no es {@code final} desde F4 M7 (doc 16 §M7): el
 * {@link Sabueso} es una subclase con {@link #detectTarget} propio (no ve:
 * detecta por ruido y brillo con radio ×1.5), HP, daño de contacto y
 * velocidad de persecución distintos — herencia y polimorfismo para el
 * informe, sobre la misma máquina de estados.</p>
 */
public class Guard extends Character {

    private final PatrolRoute route;
    private final Vec2 spawnCell;
    private final PathFinder pathFinder;

    private GuardState state = PatrolState.INSTANCE;
    private Vec2 facing = new Vec2(1f, 0f);
    private List<Vec2> path = List.of();
    private int pathIndex;
    private int waypointIndex;
    private float repathTimer;
    private int targetCellCol = -1;
    private int targetCellRow = -1;
    private Vec2 lastKnownTarget;
    private float secondsWithoutSight;
    private float searchRotateTimer;
    private float hitCooldown;
    /**
     * Espera mínima entre reacciones a ruidos (F4 M1, doc 16 §M1: «reacciona
     * a un ruido como máximo cada 3 s»): evita que una ráfaga de disparos lo
     * tenga re-apuntando cada tick. Lo baja {@link #tickTimers}.
     */
    private float noiseCooldown;
    private boolean dead;
    private float respawnSecondsLeft;

    /**
     * @param id        identificador (los asigna el {@link World}; no
     *                  comparte espacio con los de los héroes en el
     *                  {@code Snapshot}, que viajan en arreglos separados)
     * @param position  centro de la casilla de aparición
     * @param spawnCell punto de patrulla donde reaparece al morir (05 §5)
     * @param route     ruta de waypoints calculada desde el mapa (3.11)
     * @param map       el mapa (dimensiones del {@link PathFinder}; la
     *                  transitabilidad se consulta en la retícula viva del
     *                  {@link World} de cada búsqueda)
     */
    public Guard(int id, Vec2 position, Vec2 spawnCell, PatrolRoute route, WorldMap map) {
        this(id, position, spawnCell, route, map, GameConfig.GUARD_MAX_HP);
    }

    /**
     * Constructor de subclases (F4 M7, doc 16 §M7): el {@link Sabueso}
     * entra con su propio HP; la velocidad de patrulla es la del guardia
     * común (el sabueso es sigilo hasta que detecta —su velocidad 5.0 es
     * de persecución, {@link #chaseSpeed()}).
     *
     * @param maxHp HP del guardia (&ge; 1)
     */
    Guard(int id, Vec2 position, Vec2 spawnCell, PatrolRoute route, WorldMap map,
            int maxHp) {
        super(id, position, maxHp, GameConfig.GUARD_PATROL_SPEED);
        this.spawnCell = spawnCell;
        this.route = route;
        this.pathFinder = new PathFinder(map);
    }

    // ------------------------------------------------------------------
    // API pública (la usan el World, el snapshot y los tests)
    // ------------------------------------------------------------------

    /** @return la ruta de patrulla calculada desde el mapa. */
    public PatrolRoute route() {
        return route;
    }

    /** @return el punto de patrulla (centro de casilla) donde reaparece. */
    public Vec2 spawnCell() {
        return spawnCell;
    }

    /** @return el estado vigente de la máquina de estados (patrón State). */
    public GuardState state() {
        return state;
    }

    /** @return el tipo del estado vigente (lo lleva el {@code Snapshot}). */
    public GuardStateType stateType() {
        return state.type();
    }

    /**
     * Dirección a la que mira el guardia: la del último movimiento, o la
     * de barrido mientras busca. Es el eje del cono de visión
     * ({@value GameConfig#GUARD_VISION_RANGE} casillas, 90°).
     */
    public Vec2 facing() {
        return facing;
    }

    /** @return true si el guardia murió y espera su reaparición (05 §5). */
    public boolean isDead() {
        return dead;
    }

    /** @return segundos hasta reaparecer en el punto de patrulla. */
    public float respawnSecondsLeft() {
        return respawnSecondsLeft;
    }

    /**
     * Marca la muerte procesada: arranca la cuenta de reaparición
     * ({@value GameConfig#GUARD_RESPAWN_SECONDS}). Lo llama el
     * {@link World} una sola vez, en el tick en que el HP llegó a 0.
     */
    public void beginDeath() {
        this.dead = true;
        this.respawnSecondsLeft = GameConfig.GUARD_RESPAWN_SECONDS;
    }

    /**
     * Reaparece en su punto de patrulla con HP completo (05 §5: los
     * guardias «no se eliminan del juego»). Lo llama el {@link World}
     * cuando la cuenta de {@link #respawnSecondsLeft()} vence.
     */
    public void respawn() {
        restore();
        setPosition(spawnCell);
        setVelocity(Vec2.ZERO);
        dead = false;
        respawnSecondsLeft = 0f;
        hitCooldown = 0f;
        noiseCooldown = 0f;
        secondsWithoutSight = 0f;
        searchRotateTimer = 0f;
        lastKnownTarget = null;
        waypointIndex = 0;
        path = List.of();
        pathIndex = 0;
        repathTimer = 0f;
        targetCellCol = -1;
        targetCellRow = -1;
        facing = new Vec2(1f, 0f);
        state = PatrolState.INSTANCE;
    }

    /**
     * @return área cuadrada de {@link GameConfig#GUARD_SIZE} centrada en la
     *         posición (colisiones con héroes y proyectiles)
     */
    @Override
    public Rect bounds() {
        float s = GameConfig.GUARD_SIZE;
        return new Rect(position().x() - s / 2f, position().y() - s / 2f, s, s);
    }

    /**
     * Reacciona a un ruido (F4 M1, doc 16 §M1): pasa a <b>Búsqueda</b> hacia
     * el punto del ruido —no a Persecución (tiene que ver al jugador para
     * perseguirlo)— y arranca la espera de
     * {@value GameConfig#GUARD_NOISE_REACTION_COOLDOWN_SECONDS} s antes de
     * reaccionar a otro ruido. Un guardia muerto no reacciona.
     *
     * <p>El signo «?» del cliente nace de esta transición (viaja en el
     * {@code Snapshot}); el {@link ve.ucab.crystalheist.World} decide qué
     * guardias oyen (BFS por camino, los muros bloquean el sonido).</p>
     *
     * @param point punto del ruido (posición en casillas flotantes)
     * @return true si reaccionó (no estaba en espera ni muerto)
     */
    public boolean hearNoise(Vec2 point) {
        if (dead || !isAlive() || noiseCooldown > 0f) {
            return false;
        }
        alertTo(point);
        noiseCooldown = GameConfig.GUARD_NOISE_REACTION_COOLDOWN_SECONDS;
        return true;
    }

    /**
     * Alerta forzada a un punto (F4 M2, doc 16 §M1/§M2): pasa a Búsqueda
     * hacia el punto ignorando la espera de ruidos. La usa la sobrecarga del
     * Núcleo («todos los guardias pasan a Búsqueda hacia el Núcleo»): es una
     * alarma global de la partida, no un ruido del que cada guardia pueda
     * «estar cansado».
     *
     * @param point punto hacia el que buscar (posición en casillas flotantes)
     */
    public void alertTo(Vec2 point) {
        setState(SearchState.INSTANCE);
        lastKnownTarget = point;
        secondsWithoutSight = 0f;
        invalidatePath();
    }

    /**
     * Avanza además el cooldown de golpe, el de reacción a ruidos y la cuenta
     * de reaparición si está abatido.
     *
     * @param dt duración del tick en segundos
     */
    @Override
    public void tickTimers(float dt) {
        super.tickTimers(dt);
        hitCooldown = Math.max(0f, hitCooldown - dt);
        noiseCooldown = Math.max(0f, noiseCooldown - dt);
        if (dead) {
            respawnSecondsLeft = Math.max(0f, respawnSecondsLeft - dt);
        }
    }

    /**
     * Un guardia abatido no hace IA (el {@code World} gestiona su muerte y
     * reaparición); en vivo delega en el estado actual (State: patrulla,
     * persecución o búsqueda).
     *
     * @param dt duración del tick en segundos
     * @param world mundo de la partida
     */
    @Override
    public void update(float dt, World world) {
        tickTimers(dt);
        if (dead || !isAlive()) {
            // El World procesa la muerte (beginDeath) y la reaparición
            // (respawn); un guardia abatido no hace IA.
            return;
        }
        state.update(this, world, dt);
    }

    // ------------------------------------------------------------------
    // API del paquete (la usan los estados y los tests)
    // ------------------------------------------------------------------

    void setState(GuardState state) {
        this.state = state;
    }

    void setFacing(Vec2 direction) {
        if (direction.length() > 0f) {
            facing = direction.normalized();
        }
    }

    /** @return la última posición conocida del objetivo (null si nunca lo vio). */
    Vec2 lastKnownTarget() {
        return lastKnownTarget;
    }

    void setLastKnownTarget(Vec2 position) {
        this.lastKnownTarget = position;
    }

    float secondsWithoutSight() {
        return secondsWithoutSight;
    }

    void setSecondsWithoutSight(float seconds) {
        this.secondsWithoutSight = seconds;
    }

    void addSecondsWithoutSight(float dt) {
        secondsWithoutSight += dt;
    }

    int waypointIndex() {
        return waypointIndex;
    }

    /** Avanza al siguiente waypoint de la ruta (ciclo). */
    void advanceWaypoint() {
        waypointIndex++;
    }

    /** Descarta la ruta actual para forzar un recálculo en el próximo tick. */
    void invalidatePath() {
        path = List.of();
        pathIndex = 0;
        targetCellCol = -1;
        targetCellRow = -1;
    }

    /**
     * Pasa a Persecución contra un héroe detectado: registra su posición
     * como último objetivo conocido, resetea la cuenta de vista y emite
     * {@link GuardAlerted} (05 §2; el signo «!» del cliente nace de este
     * evento). Lo usan {@link PatrolState} y {@link SearchState}.
     */
    void startChase(Hero hero, World world) {
        setState(ChaseState.INSTANCE);
        lastKnownTarget = hero.position();
        secondsWithoutSight = 0f;
        invalidatePath();
        // M8 (doc 16 §M8): cada detección acredita al héroe con «guardias
        // atraídos» — la estadística de «El Cebo» (más es mejor) y el
        // desempate de «El Fantasma» (menos es mejor). Mismo evento que el
        // signo «!» del cliente: una fuente, dos lecturas.
        hero.addGuardAttracted();
        world.emitEvent(new GuardAlerted(id(), hero.id()));
    }

    // ------------------------------------------------------------------
    // Puntos de variación de subclase (F4 M7, doc 16 §M7): el Sabueso
    // sobreescribe estos hooks — herencia y polimorfismo — sin tocar los
    // estados ni el World.
    // ------------------------------------------------------------------

    /**
     * Héroe que el guardia detecta ahora mismo (RF-08): el más cercano que
     * ve en su cono o delata su brillo ({@link VisionSensor}). Los estados
     * lo llaman en vez de {@link VisionSensor#pickTarget} para que la
     * subclase pueda cambiar la detección (el sabueso no ve).
     *
     * @param world el mundo (héroes y retícula viva)
     * @return el héroe detectado, o {@code null}
     */
    Hero detectTarget(World world) {
        return VisionSensor.pickTarget(this, world.heroes(), world);
    }

    /** @return velocidad de persecución del estado Chase (casillas/s, 05 §2). */
    float chaseSpeed() {
        return GameConfig.GUARD_CHASE_SPEED;
    }

    /** @return daño por colisión en Persecución (RF-09, 01 §4.5). */
    int contactDamage() {
        return GameConfig.GUARD_CONTACT_DAMAGE;
    }

    /**
     * Multiplicador de oído (F4 M1 + M7): el {@link World} escala con él el
     * radio de un ruido antes de decidir si este guardia lo oye (BFS por
     * camino). El sabueso oye a ×{@value GameConfig#SABUESO_SENSE_RADIUS_MUL}
     * (doc 16 §M7); el guardia común, ×1. Público porque lo lee el {@link
     * World} (otro paquete) en {@code emitNoise}.
     *
     * @return multiplicador del radio de ruido (&ge; 1)
     */
    public float noiseSensitivity() {
        return 1.0f;
    }

    /**
     * Código de variante para el {@code Snapshot} (V9, F4 M7): 0 = guardia
     * común, 1 = sabueso. El cliente pinta la variante y decide si dibuja
     * el cono de visión (el sabueso no ve: sin cono).
     *
     * @return el código de variante
     */
    public int kindCode() {
        return 0;
    }

    /**
     * Recalcula la ruta A* hacia la casilla objetivo con throttling
     * (05 §4): cada {@value GameConfig#GUARD_REPATH_SECONDS} segundos o
     * antes si la casilla objetivo cambió (o la ruta se agotó).
     *
     * @param world el mundo (retícula viva)
     * @param toCol columna objetivo
     * @param toRow fila objetivo
     * @param dt    segundos del tick
     */
    void repath(World world, int toCol, int toRow, float dt) {
        repathTimer -= dt;
        boolean targetChanged = toCol != targetCellCol || toRow != targetCellRow;
        if (repathTimer <= 0f || targetChanged || pathIndex >= path.size()) {
            int col = (int) Math.floor(position().x());
            int row = (int) Math.floor(position().y());
            path = pathFinder.findPath(world, col, row, toCol, toRow);
            pathIndex = 0;
            targetCellCol = toCol;
            targetCellRow = toRow;
            repathTimer = GameConfig.GUARD_REPATH_SECONDS;
        }
    }

    /**
     * Sigue la ruta actual hacia el centro de la siguiente casilla (fix de
     * 05 §6: centrado + avance a ±{@value GameConfig#GUARD_ARRIVE_EPSILON}).
     *
     * @param speed velocidad del estado vigente (casillas/s)
     * @param dt    segundos del tick
     * @param world el mundo (colisión con hitbox de
     *              {@value GameConfig#GUARD_SIZE})
     * @return true si completó toda la ruta en este tick; false si va en
     *         ello o la ruta está vacía (objetivo inalcanzable: el guardia
     *         espera y reintenta en el próximo recálculo)
     */
    boolean followPath(float speed, float dt, World world) {
        if (path.isEmpty()) {
            return false;
        }
        while (pathIndex < path.size()) {
            Vec2 target = path.get(pathIndex);
            Vec2 to = target.minus(position());
            float dist = to.length();
            if (dist <= GameConfig.GUARD_ARRIVE_EPSILON) {
                pathIndex++;
                continue; // casilla alcanzada: la siguiente (puede ser la última)
            }
            float step = Math.min(speed * dt, dist); // no sobrepasar el centro
            Vec2 dir = to.times(1f / dist);
            setPosition(world.resolveMovement(position(), dir.times(step),
                    GameConfig.GUARD_SIZE));
            setFacing(dir);
            setVelocity(dir.times(speed));
            return false;
        }
        return true;
    }

    /**
     * Golpe de contacto en Persecución (RF-09): daña
     * ({@value GameConfig#GUARD_CONTACT_DAMAGE}) con cooldown de golpe de
     * 1 s por guardia y 0.5 s de invulnerabilidad mínima para el héroe
     * (fix de 05 §6: sin cooldown, el contacto daño en cada tick y «mata
     * de un toque»). El daño entra por la puerta única
     * {@link Character#takeDamage} (el escudo del Tanque absorbs antes).
     *
     * @param world el mundo (héroes y eventos)
     */
    void tryContactDamage(World world) {
        if (hitCooldown > 0f) {
            return;
        }
        int damage = contactDamage(); // el sabueso golpea más débil (M7)
        for (Hero hero : world.heroes()) {
            if (!hero.isAlive() || hero.isInvulnerable()) {
                continue;
            }
            if (bounds().intersects(hero.bounds())) {
                hero.takeDamage(damage);
                world.emitEvent(new HeroDamaged(hero.id(), damage));
                hitCooldown = GameConfig.GUARD_HIT_COOLDOWN_SECONDS;
                hero.setInvulnerable(GameConfig.GUARD_HIT_INVULN_SECONDS);
                return; // un golpe por tick y por guardia
            }
        }
    }

    /**
     * Barrido de mirada en Búsqueda al llegar a la última posición
     * conocida («gira mirando», 05 §2): cuarto de vuelta cada
     * {@value GameConfig#GUARD_SEARCH_ROTATE_SECONDS}.
     */
    void rotateFacing(float dt) {
        searchRotateTimer -= dt;
        if (searchRotateTimer <= 0f) {
            searchRotateTimer = GameConfig.GUARD_SEARCH_ROTATE_SECONDS;
            setFacing(nextDirection(facing));
        }
    }

    /** Sentido horario: E→S→O→N→E. */
    private static Vec2 nextDirection(Vec2 f) {
        if (f.x() > 0.5f) {
            return new Vec2(0f, 1f);
        }
        if (f.y() > 0.5f) {
            return new Vec2(-1f, 0f);
        }
        if (f.x() < -0.5f) {
            return new Vec2(0f, -1f);
        }
        return new Vec2(1f, 0f);
    }
}