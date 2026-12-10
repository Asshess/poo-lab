package ve.ucab.crystalheist;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.map.Tile;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Rect;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * El mundo de la partida: agregado que contiene la retícula de tiles (copia
 * mutable del {@link WorldMap} cargado), los héroes y el reloj de ticks
 * (doc 02, sección 8).
 *
 * <p>Un solo hilo toca el {@code World} a la vez: en F1 es la
 * {@code LocalSession} del cliente (modo solo) y en F2 será el hilo de la
 * sala del servidor. Por eso no hay {@code synchronized} aquí: la regla de
 * un hilo por sala (AGENTS.md) garantiza la consistencia.</p>
 *
 * <p>La aleatoriedad usa el {@link Random} inyectado por el constructor
 * (regla de oro 4: determinismo con semilla); los temporizadores se cuentan
 * en ticks, no con el reloj del sistema.</p>
 */
public final class World {

    /** Tolerancia para tratar el roce de un borde de casilla como "no colisión". */
    private static final float EPS = 1e-4f;

    private final WorldMap map;
    private final Tile[][] grid;
    private final List<Hero> heroes;
    private final Random random;
    private final List<GameEvent> pendingEvents = new ArrayList<>();
    private long tickCount;

    /**
     * @param map mapa cargado (el {@code World} copia su retícula y la hace
     *            suya: los bloques rotos y los muros del Saboteador viven en
     *            la copia)
     * @param random generador con semilla inyectada (determinismo)
     */
    public World(WorldMap map, Random random) {
        this.map = map;
        this.grid = copyGrid(map.grid());
        this.heroes = new ArrayList<>();
        this.random = random;
    }

    private static Tile[][] copyGrid(Tile[][] source) {
        Tile[][] copy = new Tile[source.length][];
        for (int row = 0; row < source.length; row++) {
            copy[row] = source[row].clone();
        }
        return copy;
    }

    /** @return el mapa de origen (metadatos: Núcleo, spawns, zonas). */
    public WorldMap map() {
        return map;
    }

    /** @return el generador aleatorio de la partida (semilla inyectada). */
    public Random random() {
        return random;
    }

    /** @return número de ticks simulados. */
    public long tickCount() {
        return tickCount;
    }

    /**
     * Registra un héroe en la partida.
     *
     * @throws IllegalArgumentException si ya existe un héroe con ese id
     */
    public void addHero(Hero hero) {
        for (Hero existing : heroes) {
            if (existing.id() == hero.id()) {
                throw new IllegalArgumentException("ya existe un héroe con el id " + hero.id());
            }
        }
        heroes.add(hero);
    }

    /** @return la lista de héroes de la partida (orden de registro). */
    public List<Hero> heroes() {
        return List.copyOf(heroes);
    }

    /**
     * @param id id del héroe
     * @return el héroe
     * @throws IllegalArgumentException si no existe
     */
    public Hero hero(int id) {
        for (Hero hero : heroes) {
            if (hero.id() == id) {
                return hero;
            }
        }
        throw new IllegalArgumentException("no hay héroe con el id " + id);
    }

    /**
     * Aplica la intención de movimiento de un jugador (doc 02 §8, paso 1).
     *
     * @param heroId id del héroe
     * @param direction dirección pedida o {@link Vec2#ZERO} para detenerse
     */
    public void setMoveIntent(int heroId, Vec2 direction) {
        hero(heroId).setMoveIntent(direction);
    }

    /**
     * Avanza la simulación un tick (doc 02 §8, orden fijo). En F1 solo el
     * paso de héroes existe; los siguientes pasos (proyectiles, guardias,
     * recolección, victoria) se añaden en F2/F3 manteniendo el orden.
     *
     * @param dt duración del tick en segundos
     */
    public void tick(float dt) {
        for (Hero hero : heroes) {
            hero.update(dt, this);
        }
        tickCount++;
    }

    /**
     * Devuelve y vacía los eventos emitidos desde el último drenado
     * (mecanismo de eventos, doc 02 §6): un solo consumidor, orden
     * determinista de emisión.
     */
    public List<GameEvent> drainEvents() {
        List<GameEvent> out = List.copyOf(pendingEvents);
        pendingEvents.clear();
        return out;
    }

    void emitEvent(GameEvent event) {
        pendingEvents.add(event);
    }

    /** @return el tile (mutable) de la casilla; lanza si está fuera de la retícula. */
    public Tile tileAt(int col, int row) {
        return grid[row][col];
    }

    /**
     * Sustituye el tile de una casilla (bloques rotos, muros del
     * Saboteador).
     *
     * @throws IllegalArgumentException si la casilla no existe
     */
    public void placeTile(int col, int row, Tile tile) {
        if (!map.inBounds(col, row)) {
            throw new IllegalArgumentException("la casilla (" + col + "," + row + ") no existe");
        }
        grid[row][col] = tile;
    }

    /** @return true si una entidad puede ocupar la casilla (fuera de la retícula = muro). */
    public boolean isWalkable(int col, int row) {
        return map.inBounds(col, row) && grid[row][col].isWalkable();
    }

    /**
     * Mueve una entidad desde {@code from} aplicando {@code delta} con
     * colisión AABB resuelta <b>por eje</b> (primero X, luego Y; tarea 1.2):
     * al chocar contra un muro, la posición se ajusta hasta la cara del muro
     * y la entidad puede deslizar por el otro eje.
     *
     * @param from posición actual (centro de la entidad)
     * @param delta desplazamiento pedido en este tick (en casillas)
     * @return la posición final efectiva
     */
    public Vec2 resolveMovement(Vec2 from, Vec2 delta) {
        float size = GameConfig.HERO_SIZE;
        float x = from.x();
        float y = from.y();
        if (delta.x() != 0f) {
            Rect probe = rectCentrado(x + delta.x(), y, size);
            if (!collides(probe)) {
                x += delta.x();
            } else {
                ProbeRange range = probeRange(probe);
                // La cara del muro bloqueante: el borde del héroe se pega a ella
                // y el otro eje (Y) sigue resuelto por separado (deslizamiento).
                x = delta.x() > 0
                        ? range.minBlockingCol() - size / 2f
                        : range.maxBlockingCol() + 1f + size / 2f;
            }
        }
        if (delta.y() != 0f) {
            Rect probe = rectCentrado(x, y + delta.y(), size);
            if (!collides(probe)) {
                y += delta.y();
            } else {
                ProbeRange range = probeRange(probe);
                y = delta.y() > 0
                        ? range.minBlockingRow() - size / 2f
                        : range.maxBlockingRow() + 1f + size / 2f;
            }
        }
        return new Vec2(x, y);
    }

    /** AABB de una entidad de {@code size} centrada en ({@code cx}, {@code cy}). */
    private static Rect rectCentrado(float cx, float cy, float size) {
        return new Rect(cx - size / 2f, cy - size / 2f, size, size);
    }

    /** @return true si el rectángulo (centro de la entidad) pisa algún tile no pisable. */
    public boolean collides(Rect area) {
        ProbeRange range = probeRange(area);
        for (int row = range.minRow(); row <= range.maxRow(); row++) {
            for (int col = range.minCol(); col <= range.maxCol(); col++) {
                if (!isWalkable(col, row)) {
                    return true;
                }
            }
        }
        return false;
    }

    private ProbeRange probeRange(Rect area) {
        int minCol = (int) Math.floor(area.x() + EPS);
        int maxCol = (int) Math.floor(area.x() + area.width() - EPS);
        int minRow = (int) Math.floor(area.y() + EPS);
        int maxRow = (int) Math.floor(area.y() + area.height() - EPS);
        int minBlockingCol = Integer.MAX_VALUE;
        int maxBlockingCol = Integer.MIN_VALUE;
        int minBlockingRow = Integer.MAX_VALUE;
        int maxBlockingRow = Integer.MIN_VALUE;
        for (int row = minRow; row <= maxRow; row++) {
            for (int col = minCol; col <= maxCol; col++) {
                if (!isWalkable(col, row)) {
                    minBlockingCol = Math.min(minBlockingCol, col);
                    maxBlockingCol = Math.max(maxBlockingCol, col);
                    minBlockingRow = Math.min(minBlockingRow, row);
                    maxBlockingRow = Math.max(maxBlockingRow, row);
                }
            }
        }
        return new ProbeRange(minCol, maxCol, minRow, maxRow,
                minBlockingCol, maxBlockingCol, minBlockingRow, maxBlockingRow);
    }

    /** Rango de casillas sonda + caras de los tiles que bloquean dentro de ella. */
    private record ProbeRange(int minCol, int maxCol, int minRow, int maxRow,
            int minBlockingCol, int maxBlockingCol, int minBlockingRow, int maxBlockingRow) {
    }
}
