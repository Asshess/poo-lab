package ve.ucab.crystalheist.client;

import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.net.HeroState;
import ve.ucab.crystalheist.net.MoveIntent;
import ve.ucab.crystalheist.net.Snapshot;

/**
 * Predicción del héroe local + reconciliación (plan 04 §5, decisión 5 de
 * {@code docs/PROMPT-F2.md}): el cliente aplica el movimiento local
 * al instante (que un rival en VPS se mueva sin latencia se siente) y
 * <b>reconcilia</b> cuando llega cada {@link Snapshot}:
 *
 * <ul>
 *   <li>primera vez: se ancla a la posición del servidor;</li>
 *   <li>si la predicción está a menos de {@link #RECONCILE_TOLERANCE}
 *       casillas del servidor: se conserva la posición local, porque
 *       {@link #advance} ya recorrió lo mismo que el servidor entre
 *       snapshot y snapshot (sumar además el delta del servidor
 *       duplicaría el movimiento y haría oscilar la posición hacia
 *       adelante y hacia atrás cada pocos snapshots);</li>
 *   <li>si divergió (un muro que la predicción no vio, un golpe que la
 *       frenó): se pega a la posición del servidor y sigue predicando
 *       desde ahí.</li>
 * </ul>
 *
 * <p>La secuencia del {@code MoveIntent} ({@link #lastSequence}) se
 * conserva como referencia del último intent enviado; el snapshot de F2
 * no la replica, así que la reconciliación se basa en la tolerancia.</p>
 *
 * <p>La predicción espeja {@code Hero.update} + {@code
 * World.resolveMovement} (velocidad de la clase, normalización de la
 * diagonal, colisión por eje contra la {@link CollisionGrid} local), de
 * modo que no diverja del servidor mientras no haya eventos que el
 * cliente no sepa.</p>
 */
public final class HeroPrediction {

    /**
     * Distancia (casillas) bajo la cual la predicción se considera en
     * sintonía con el servidor (corrección por delta); por encima,
     * divergencia (pegar al servidor). ~ media casilla: menos que la
     * distancia que un héroe recorre en 2 snapshots (4.5 * 0.1 = 0.45
     * para el más rápido, diagonal normalizada).
     */
    static final float RECONCILE_TOLERANCE = 0.5f;

    private final int localId;
    private float x;
    private float y;
    private boolean synced;
    private boolean hasSpawn;
    private int mask;
    private int lastSequence;
    private float speed;
    private int hp;
    private boolean alive;
    private HeroState state = HeroState.ACTIVE;
    private HeroClass heroClass;

    /**
     * @param localId id del héroe local (el de {@code HelloAccepted})
     * @param heroClass clase elegida en el lobby (da la velocidad)
     */
    public HeroPrediction(int localId, HeroClass heroClass) {
        this.localId = localId;
        if (heroClass != null) {
            this.heroClass = heroClass;
            this.speed = heroClass.baseSpeed();
        }
    }

    /**
     * Posición inicial de la partida (el spawn del {@code MatchStart}),
     * para poder dibujar el héroe antes de que llegue el primer snapshot.
     *
     * @param x celda de spawn (centro)
     * @param y fila de spawn (centro)
     */
    public void onSpawn(float x, float y) {
        if (!synced) {
            this.x = x;
            this.y = y;
            hasSpawn = true;
        }
    }

    /**
     * @return true si la predicción ya tiene posición (spawn o snapshot)
     *         y puede dibujarse
     */
    public boolean hasPosition() {
        return synced || hasSpawn;
    }

    /**
     * Se llama cuando el cliente <b>envía</b> una intención de
     * movimiento: la predicción la aplica al instante.
     *
     * @param mask bitmask de direcciones (los bits de
     *             {@link ve.ucab.crystalheist.net.MoveIntent})
     * @param sequence número de secuencia de esa intención
     */
    public void onIntentSent(int mask, int sequence) {
        this.mask = mask;
        this.lastSequence = sequence;
    }

    /**
     * Reconcilia con un snapshot recibido (lo llama el hilo de render al
     * procesar el estado; los snapshots van por el buffer y este método se
     * alimenta del snapshot <b>más reciente</b> para el héroe local).
     *
     * @param hero héroe del snapshot (solo actúa si es el local)
     * @return true si la posición se corrigió (ancla, delta o pegada)
     */
    public boolean onSnapshot(Snapshot.SnapshotHero hero) {
        if (hero.id() != localId) {
            return false;
        }
        if (hero.heroClass() != null && hero.heroClass() != this.heroClass) {
            this.heroClass = hero.heroClass();
            this.speed = hero.heroClass().baseSpeed();
        }
        this.hp = hero.hp();
        this.alive = hero.alive();
        this.state = hero.state();
        if (!synced) {
            x = hero.xTenths() / 10f;
            y = hero.yTenths() / 10f;
            synced = true;
            return true;
        }
        float serverX = hero.xTenths() / 10f;
        float serverY = hero.yTenths() / 10f;
        float dx = x - serverX;
        float dy = y - serverY;
        boolean corrected = false;
        if (dx * dx + dy * dy > RECONCILE_TOLERANCE * RECONCILE_TOLERANCE) {
            // divergencia: el servidor vio algo que la predicción no
            x = serverX;
            y = serverY;
            corrected = true;
        }
        // en sintonía no se toca x/y: advance() ya aplicó el movimiento
        // local equivalente. No se suma el delta del servidor (double
        // counting: la posición se adelantaba hasta 0.6 casillas y saltaba
        // atrás al superar la tolerancia).
        return corrected;
    }

    /**
     * Avanza la predicción un paso (lo llama el render cada fotograma).
     *
     * @param dt segundos desde el último fotograma
     * @param grid retícula de colisión local
     */
    public void advance(float dt, CollisionGrid grid) {
        if (!synced || !alive || mask == 0 || speed <= 0f) {
            return;
        }
        float mx = ((mask & MoveIntent.EAST_BIT) != 0 ? 1 : 0)
                - ((mask & MoveIntent.WEST_BIT) != 0 ? 1 : 0);
        float my = ((mask & MoveIntent.SOUTH_BIT) != 0 ? 1 : 0)
                - ((mask & MoveIntent.NORTH_BIT) != 0 ? 1 : 0);
        Vec2 direction = new Vec2(mx, my);
        Vec2 step = direction.normalized().times(speed * dt);
        Vec2 next = grid.resolveMovement(x, y, step);
        x = next.x();
        y = next.y();
    }

    /** @return posición X predicha, en casillas. */
    public float x() {
        return x;
    }

    /** @return posición Y predicha, en casillas. */
    public float y() {
        return y;
    }

    /** @return true si ya se ancló a un snapshot. */
    public boolean isSynced() {
        return synced;
    }

    /** @return secuencia del último {@code MoveIntent} enviado. */
    public int lastSequence() {
        return lastSequence;
    }

    /** @return la intención de movimiento en curso (bitmask). */
    public int mask() {
        return mask;
    }

    /** @return HP último conocido del héroe local. */
    public int hp() {
        return hp;
    }

    /** @return true si el héroe local tiene vida. */
    public boolean alive() {
        return alive;
    }

    /** @return estado último conocido (activo / dormido / muerto). */
    public HeroState state() {
        return state;
    }

    /** @return clase del héroe local (o la elegida en el lobby). */
    public HeroClass heroClass() {
        return heroClass;
    }

    /** @return true si el héroe debe pintarse translúcido (dormido o muerto). */
    public boolean isDimmed() {
        return state == HeroState.DORMANT || state == HeroState.DEAD;
    }
}
