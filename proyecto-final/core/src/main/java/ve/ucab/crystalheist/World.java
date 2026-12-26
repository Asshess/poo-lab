package ve.ucab.crystalheist;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import ve.ucab.crystalheist.event.BlockDestroyed;
import ve.ucab.crystalheist.event.CrystalDeposited;
import ve.ucab.crystalheist.event.CrystalDropped;
import ve.ucab.crystalheist.event.CrystalPicked;
import ve.ucab.crystalheist.event.CrystalSpawned;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.HeroDied;
import ve.ucab.crystalheist.event.HeroRespawned;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.map.ArtificialWall;
import ve.ucab.crystalheist.map.EnergyCore;
import ve.ucab.crystalheist.map.FloorTile;
import ve.ucab.crystalheist.map.Tile;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Projectile;
import ve.ucab.crystalheist.model.Rect;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * El mundo de la partida: agregado que contiene la retícula de tiles (copia
 * mutable del {@link WorldMap} cargado), los héroes, los cristales, el
 * {@link EnergyCore} y el reloj de ticks (doc 02, sección 8).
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
    private final List<Projectile> projectiles = new ArrayList<>();
    private final List<Crystal> crystals = new ArrayList<>();
    /**
     * Índice de jugador (1..3) de cada héroe: define su Spawn Point
     * (respawn, RF-17) y su Zona de Escape (depósito, RF-11). Es el mismo
     * índice que usa {@code MatchStart} para spawns y zonas.
     */
    private final Map<Integer, Integer> playerIndexByHero = new LinkedHashMap<>();
    /** El Núcleo de Energía (RF-10); {@code null} si el mapa no tiene casilla de Núcleo. */
    private final EnergyCore energyCore;
    private long tickCount;
    private float timeSeconds;
    private int nextProjectileId = 1;
    private int nextCrystalId = 1;

    /**
     * @param map mapa cargado (el {@code World} copia su retícula y la hace
     *            suya: los bloques rotos y los muros del Saboteador viven en
     *            la copia)
     * @param random generador con semilla inyectada (determinismo)
     */
    public World(WorldMap map, Random random) {
        this.map = map;
        // map.grid() ya devuelve una copia privada (ver WorldMap): esta es la
        // retícula mutable que el World puede alterar (bloques rotos, muros).
        this.grid = map.grid();
        this.heroes = new ArrayList<>();
        this.random = random;
        this.energyCore = map.core() == null ? null : new EnergyCore(map.core());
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
     * Registra un héroe en la partida con su índice de jugador (1..3): el
     * mismo que usa {@code MatchStart} para spawns y zonas. El índice
     * define dónde renace (RF-17) y en qué Zona de Escape deposita (RF-11).
     *
     * @param hero        el héroe
     * @param playerIndex índice de jugador (1..3)
     * @throws IllegalArgumentException si ya existe un héroe con ese id o el
     *                                  índice está fuera de 1..3
     */
    public void addHero(Hero hero, int playerIndex) {
        if (playerIndex < 1 || playerIndex > 3) {
            throw new IllegalArgumentException(
                    "el índice de jugador debe estar entre 1 y 3: " + playerIndex);
        }
        for (Hero existing : heroes) {
            if (existing.id() == hero.id()) {
                throw new IllegalArgumentException("ya existe un héroe con el id " + hero.id());
            }
        }
        heroes.add(hero);
        playerIndexByHero.put(hero.id(), playerIndex);
    }

    /** @return el índice de jugador (1..3) del héroe, o {@code null} si no está registrado. */
    public Integer playerIndexOf(int heroId) {
        return playerIndexByHero.get(heroId);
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
        Hero found = findHero(id);
        if (found == null) {
            throw new IllegalArgumentException("no hay héroe con el id " + id);
        }
        return found;
    }

    /** @return el héroe con ese id, o {@code null} si no existe. */
    private Hero findHero(int heroId) {
        for (Hero hero : heroes) {
            if (hero.id() == heroId) {
                return hero;
            }
        }
        return null;
    }

    /**
     * Quita un héroe de la partida: cuando un jugador se desconecta, su
     * héroe queda dormido 30 s (900 ticks) y luego se retira con este
     * método (doc 04 §7). Los proyectiles que ya lanzó siguen volando:
     * pertenecen al mundo, no al héroe.
     *
     * @param heroId id del héroe
     * @throws IllegalArgumentException si no existe
     */
    public void removeHero(int heroId) {
        Hero target = hero(heroId);
        heroes.remove(target);
        playerIndexByHero.remove(heroId);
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
     * Avanza la simulación un tick (doc 02 §8, orden fijo: héroes y sus
     * temporizadores, proyectiles, muerte/respawn, cristales —recogida y
     * Núcleo—, depósito; guardias, trampas y victoria se añaden en las fases
     * de F3 manteniendo el orden).
     *
     * @param dt duración del tick en segundos
     */
    public void tick(float dt) {
        timeSeconds += dt;
        for (Hero hero : heroes) {
            hero.tickTimers(dt);
            hero.update(dt, this);
        }
        for (Projectile projectile : projectiles) {
            projectile.update(dt, this);
        }
        projectiles.removeIf(p -> !p.isAlive());
        updateHeroesLife();
        updateCrystals();
        updateDeposits();
        if (energyCore != null) {
            energyCore.tick(dt, this);
        }
        tickCount++;
    }

    /**
     * Paso de vida (fase 2 de F3, RF-14/17): procesa las muertes nuevas
     * (HP llegó a 0: el inventario se derrama en el sitio y arranca la
     * cuenta de respawn) y los respawn vencidos (vuelve al Spawn Point con
     * HP completo e invulnerabilidad de spawn). El orden es el de registro
     * de héroes (determinista, regla de oro 4).
     */
    private void updateHeroesLife() {
        for (Hero hero : heroes) {
            if (hero.isAlive()) {
                continue;
            }
            if (!hero.isDead()) {
                die(hero);
            } else if (hero.respawnSecondsLeft() <= 0f) {
                respawn(hero);
            }
        }
    }

    /**
     * Procesa la muerte de un héroe (RF-14): emite {@link HeroDied}, vacía
     * su inventario y derrama cada cristal <b>en el sitio de la muerte</b>
     * (suelto y recogida por cualquiera; emite {@link CrystalDropped}).
     *
     * <p>El derrame va a la posición exacta de la muerte, sin dispersión:
     * «en el sitio» literal del requisito, y una casilla adyacente puede
     * ser muro (un cristal dispersado dentro de un muro sería irrecuperable
     * y se perdería del juego).</p>
     */
    private void die(Hero hero) {
        hero.beginDeath();
        emitEvent(new HeroDied(hero.id()));
        Vec2 deathSpot = hero.position();
        for (Crystal crystal : hero.drainInventory()) {
            crystal.release();
            crystal.setPosition(deathSpot);
            emitEvent(new CrystalDropped(crystal.id(), hero.id()));
        }
    }

    /**
     * Devuelve un héroe a su Spawn Point con HP completo e
     * invulnerabilidad de spawn (RF-17) y emite {@link HeroRespawned}.
     *
     * <p>El mapa de una partida siempre tiene el spawn de cada jugador
     * (la sala crea los héroes en {@code map.spawnCenter(i+1)}), así que
     * {@code spawnCenter} no puede fallar aquí.</p>
     */
    private void respawn(Hero hero) {
        Integer playerIndex = playerIndexByHero.get(hero.id());
        hero.finishDeath();
        hero.restore();
        if (playerIndex != null) {
            hero.setPosition(map.spawnCenter(playerIndex));
        }
        hero.setInvulnerable(GameConfig.SPAWN_INVULNERABLE_SECONDS);
        emitEvent(new HeroRespawned(hero.id()));
    }

    /**
     * Paso de depósito (fase 2 de F3, RF-11): un héroe vivo que pisa su
     * propia Zona de Escape con cristales en el inventario los deposita
     * todos de una vez —salen del mapa y suman a su puntaje
     * {@code deposited}— y emite {@link CrystalDeposited}. Solo cuenta la
     * zona del héroe (entrar a la de otro no deposita) y la casilla que se
     * toma es la del centro del héroe.
     */
    private void updateDeposits() {
        for (Hero hero : heroes) {
            if (!hero.isAlive() || hero.crystalCount() == 0) {
                continue;
            }
            Integer playerIndex = playerIndexByHero.get(hero.id());
            if (playerIndex == null) {
                continue;
            }
            int col = (int) Math.floor(hero.position().x());
            int row = (int) Math.floor(hero.position().y());
            boolean inOwnZone = false;
            for (Vec2 cell : map.zoneCells(playerIndex)) {
                if ((int) cell.x() == col && (int) cell.y() == row) {
                    inOwnZone = true;
                    break;
                }
            }
            if (inOwnZone) {
                deposit(hero);
            }
        }
    }

    /** Vacía el inventario del héroe: los cristales salen del mapa y suman al puntaje. */
    private void deposit(Hero hero) {
        List<Crystal> deposited = hero.drainInventory();
        crystals.removeAll(deposited);
        hero.addDeposited(deposited.size());
        emitEvent(new CrystalDeposited(hero.id(), deposited.size()));
    }

    /**
     * Reloj de la partida en segundos acumulados (regla de oro 4: los
     * cooldowns se miden contra este reloj, no contra el sistema).
     */
    public float now() {
        return timeSeconds;
    }

    /**
     * Disparo primario (RF-05): crea un proyectil si la cadencia de la
     * clase lo permite.
     *
     * @param heroId    id del héroe
     * @param direction dirección del disparo (se normaliza)
     * @return true si el disparo se lanzó
     */
    public boolean shoot(int heroId, Vec2 direction) {
        if (direction.length() == 0f) {
            return false;
        }
        Hero hero = hero(heroId);
        if (!hero.isAlive() || !hero.tryBeginAttack(now())) {
            return false;
        }
        spawnProjectile(hero, direction, hero.heroClass().primaryDamage(), 0);
        return true;
    }

    /**
     * Crea un proyectil desde la posición de un héroe (lo usan el disparo
     * primario y las habilidades).
     *
     * @param owner      héroe dueño
     * @param direction  dirección de vuelo
     * @param damage     daño por impacto
     * @param pierceLeft bloques destructibles que puede atravesar
     * @return el proyectil creado
     */
    public Projectile spawnProjectile(Hero owner, Vec2 direction, int damage, int pierceLeft) {
        Projectile projectile = new Projectile(nextProjectileId++, owner.position(),
                direction, owner.id(), damage, pierceLeft);
        projectiles.add(projectile);
        return projectile;
    }

    /** @return los proyectiles en vuelo (solo lectura). */
    public List<Projectile> projectiles() {
        return List.copyOf(projectiles);
    }

    /**
     * Crea un cristal suelto en la posición dada, lo registra y emite
     * {@link CrystalSpawned} (lo usa el {@link EnergyCore} al vencer su
     * periodo; el derrame por muerte lo reutilizará la fase 2).
     *
     * @param position posición de nacimiento en casillas flotantes
     * @return el cristal creado
     */
    public Crystal spawnCrystal(Vec2 position) {
        Crystal crystal = new Crystal(nextCrystalId++, position);
        crystals.add(crystal);
        emitEvent(new CrystalSpawned(crystal.id()));
        return crystal;
    }

    /** @return los cristales de la partida (sueltos y llevados), en orden de creación. */
    public List<Crystal> crystals() {
        return List.copyOf(crystals);
    }

    /** @return cuántos cristales sueltos hay en el mapa (tope del Núcleo, RF-10). */
    public int looseCrystalCount() {
        int count = 0;
        for (Crystal crystal : crystals) {
            if (crystal.isLoose()) {
                count++;
            }
        }
        return count;
    }

    /**
     * Paso 6 del tick (doc 02 §8): los cristales que lleva un héroe siguen
     * su posición —y se sueltan si el portador ya no está— y los cristales
     * sueltos se recogen por colisión punto-vs-AABB con el héroe (RF-11).
     * El orden es el de la lista (determinista, regla de oro 4).
     */
    private void updateCrystals() {
        for (Crystal crystal : crystals) {
            if (crystal.carrierId() == Crystal.LOOSE) {
                continue;
            }
            Hero carrier = findHero(crystal.carrierId());
            if (carrier == null) {
                crystal.release(); // el portador se fue: queda suelto en el sitio
                continue;
            }
            crystal.setPosition(carrier.position());
        }
        for (Crystal crystal : crystals) {
            if (!crystal.isLoose()) {
                continue;
            }
            for (Hero hero : heroes) {
                if (hero.isAlive()
                        && hero.bounds().contains(crystal.position().x(), crystal.position().y())) {
                    crystal.assignTo(hero.id());
                    hero.pickUp(crystal);
                    emitEvent(new CrystalPicked(crystal.id(), hero.id()));
                    break;
                }
            }
        }
    }

    /**
     * Activa la habilidad especial del héroe (RF-06).
     *
     * @param heroId id del héroe
     * @return true si la habilidad se activó
     */
    public boolean activateAbility(int heroId) {
        return hero(heroId).useAbility(this);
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

    /**
     * Emite un evento de juego (doc 02 §6). Lo llaman las entidades dentro
     * del mundo (proyectiles, habilidades) y el propio mundo.
     */
    public void emitEvent(GameEvent event) {
        pendingEvents.add(event);
    }

    /**
     * Héroe cuyo AABB toca el segmento (x0,y0)→(x1,y1) (colisión por
     * barrido del proyectil), o {@code null}. Excluye al dueño del
     * proyectil.
     */
    public Hero heroOnSegment(float x0, float y0, float x1, float y1, int excludeId) {
        for (Hero hero : heroes) {
            if (hero.id() != excludeId && hero.bounds().intersectsSegment(x0, y0, x1, y1)) {
                return hero;
            }
        }
        return null;
    }

    /**
     * Rompe todos los bloques destructibles dentro del rectángulo (los
     * convierte en piso y emite {@link BlockDestroyed}). Lo usa la
     * embestida del Tanque para atravesarlos al contacto (RF-06b).
     */
    public void breakDestructibleBlocksIn(Rect area) {
        int minCol = (int) Math.floor(area.x());
        int maxCol = (int) Math.floor(area.x() + area.width());
        int minRow = (int) Math.floor(area.y());
        int maxRow = (int) Math.floor(area.y() + area.height());
        for (int row = minRow; row <= maxRow; row++) {
            for (int col = minCol; col <= maxCol; col++) {
                if (map.inBounds(col, row) && grid[row][col].isDestructible()) {
                    grid[row][col] = FloorTile.INSTANCE;
                    emitEvent(new BlockDestroyed(col, row));
                }
            }
        }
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
     * Casilla objetivo del muro del Saboteador: la casilla contigua en el eje
     * principal de la mirada del héroe (decisión 6).
     */
    public Vec2 wallTargetCell(Hero hero) {
        Vec2 f = hero.facing();
        int dx;
        int dy;
        if (Math.abs(f.x()) >= Math.abs(f.y())) {
            dx = (int) Math.signum(f.x());
            dy = 0;
        } else {
            dx = 0;
            dy = (int) Math.signum(f.y());
        }
        if (dx == 0 && dy == 0) {
            dx = 1;
        }
        return new Vec2((int) Math.floor(hero.position().x()) + dx,
                (int) Math.floor(hero.position().y()) + dy);
    }

    /**
     * Intenta colocar un muro artificial (RF-06c, decisión 6): la celda debe
     * existir, estar libre y no superar el tope de muros activos; además un
     * BFS verifica que el mapa siga conectado: cada Spawn hacia el Núcleo y
     * el Núcleo hacia la Zona de escape de cada jugador. Si algo falla, la
     * celda queda como estaba y se devuelve {@code false}.
     *
     * @param cell celda destino (coordenadas de casilla)
     * @return true si el muro se colocó
     */
    public boolean tryPlaceArtificialWall(Vec2 cell) {
        int col = (int) Math.floor(cell.x());
        int row = (int) Math.floor(cell.y());
        if (!map.inBounds(col, row) || !grid[row][col].isWalkable()) {
            return false;
        }
        if (countArtificialWalls() >= GameConfig.MAX_ARTIFICIAL_WALLS) {
            return false;
        }
        Tile previous = grid[row][col];
        grid[row][col] = ArtificialWall.INSTANCE;
        boolean connected = true;
        for (int player = 1; player <= 3 && connected; player++) {
            Vec2 spawn = map.spawn(player);
            if (spawn == null) {
                continue; // el mapa no tiene este jugador
            }
            connected = connected(spawn, map.core())
                    && connectedToZone(map.core(), player);
        }
        if (!connected) {
            grid[row][col] = previous;
            return false;
        }
        return true;
    }

    /** @return cuántos muros artificiales hay en la retícula. */
    public int countArtificialWalls() {
        int count = 0;
        for (int row = 0; row < grid.length; row++) {
            for (int col = 0; col < grid[row].length; col++) {
                if (grid[row][col] instanceof ArtificialWall) {
                    count++;
                }
            }
        }
        return count;
    }

    /**
     * BFS: ¿se puede caminar de {@code from} a {@code to} por casillas
     * pisables? (La conectividad del mapa para la validación del muro del
     * Saboteador; los bloques cuentan como muro.)
     */
    public boolean connected(Vec2 from, Vec2 to) {
        int sx = (int) Math.floor(from.x());
        int sy = (int) Math.floor(from.y());
        int tx = (int) Math.floor(to.x());
        int ty = (int) Math.floor(to.y());
        if (!map.inBounds(sx, sy) || !map.inBounds(tx, ty)) {
            return false;
        }
        if (sx == tx && sy == ty) {
            return true;
        }
        if (!isWalkable(sx, sy) || !isWalkable(tx, ty)) {
            return false;
        }
        ArrayDeque<Vec2> queue = new ArrayDeque<>();
        Set<Vec2> seen = new HashSet<>();
        queue.add(new Vec2(sx, sy));
        seen.add(new Vec2(sx, sy));
        int[] dx = {1, -1, 0, 0};
        int[] dy = {0, 0, 1, -1};
        while (!queue.isEmpty()) {
            Vec2 current = queue.poll();
            for (int k = 0; k < 4; k++) {
                int nc = (int) current.x() + dx[k];
                int nr = (int) current.y() + dy[k];
                if (nc == tx && nr == ty) {
                    return true;
                }
                if (isWalkable(nc, nr) && seen.add(new Vec2(nc, nr))) {
                    queue.add(new Vec2(nc, nr));
                }
            }
        }
        return false;
    }

    /**
     * @param player 1..3
     * @return true si el núcleo llega a alguna casilla de la Zona de escape
     *         del jugador por casillas pisables (un jugador sin zona no
     *         puede quedar cortado, por lo que devuelve true)
     */
    private boolean connectedToZone(Vec2 core, int player) {
        List<Vec2> zone = map.zoneCells(player);
        if (zone.isEmpty()) {
            return true;
        }
        for (Vec2 zoneCell : zone) {
            if (connected(core, zoneCell)) {
                return true;
            }
        }
        return false;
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
