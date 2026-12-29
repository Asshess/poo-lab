package ve.ucab.crystalheist;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import ve.ucab.crystalheist.combat.Trap;
import ve.ucab.crystalheist.event.BarrelExploded;
import ve.ucab.crystalheist.event.BlockDestroyed;
import ve.ucab.crystalheist.event.BonusPicked;
import ve.ucab.crystalheist.event.BonusSpawned;
import ve.ucab.crystalheist.event.CrystalDeposited;
import ve.ucab.crystalheist.event.CrystalDropped;
import ve.ucab.crystalheist.event.CrystalPicked;
import ve.ucab.crystalheist.event.CrystalSpawned;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.HeroDamaged;
import ve.ucab.crystalheist.event.HeroDied;
import ve.ucab.crystalheist.event.HeroRespawned;
import ve.ucab.crystalheist.event.LeaderCleared;
import ve.ucab.crystalheist.event.LeaderMarked;
import ve.ucab.crystalheist.event.NoiseEmitted;
import ve.ucab.crystalheist.event.TrapExploded;
import ve.ucab.crystalheist.event.TrapPlaced;
import ve.ucab.crystalheist.guard.Camera;
import ve.ucab.crystalheist.guard.Guard;
import ve.ucab.crystalheist.guard.GuardSpawner;
import ve.ucab.crystalheist.guard.PatrolRoute;
import ve.ucab.crystalheist.guard.PathFinder;
import ve.ucab.crystalheist.guard.Sabueso;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.item.Bonus;
import ve.ucab.crystalheist.item.BonusFactory;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.map.ArtificialWall;
import ve.ucab.crystalheist.map.DestructibleBlock;
import ve.ucab.crystalheist.map.EnergyCore;
import ve.ucab.crystalheist.map.ExplosiveBarrel;
import ve.ucab.crystalheist.map.FloorTile;
import ve.ucab.crystalheist.map.Tile;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Projectile;
import ve.ucab.crystalheist.model.Rect;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.ExtractionVictory;
import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.GameConfig;
import ve.ucab.crystalheist.rules.MatchRules;
import ve.ucab.crystalheist.rules.Mutator;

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
    /** Guardias de la partida (RF-07…09); vacía si nadie llamó a {@link #spawnInitialGuards()}. */
    private final List<Guard> guards = new ArrayList<>();
    /**
     * Cámaras de seguridad fijas en muros (F4 M7, doc 16 §M7); vacía si
     * nadie llamó a {@link #spawnCameras()} (flag {@code guardVariety}
     * apagado o modo solo).
     */
    private final List<Camera> cameras = new ArrayList<>();
    private boolean camerasSpawned;
    private int nextCameraId = 1;
    /** Trampas explosivas activas del Saboteador (RF-06c, ambig. 4). */
    private final List<Trap> traps = new ArrayList<>();
    /**
     * Explosiones de barril pendientes por el retraso de cadena (F4 M6, doc
     * 16 §M6: «cadena con 0.2 s de retraso para que se vea»). El orden es
     * de agenda (determinista, regla de oro 4); {@link #updateBarrels} las
     * detona cuando su hora llega.
     */
    private final List<PendingBarrel> pendingBarrels = new ArrayList<>();
    private final Random random;
    /**
     * Reglas de balance de la partida (F4 fase 5, doc 16 §M3): el objeto
     * Strategy que reemplaza la lectura directa de {@link GameConfig} para los
     * valores que cambia el mutador. Lo inyecta el constructor (la sala del
     * servidor y la sesión solo lo crean con {@link MatchRules#of(Mutator)});
     * con {@link Mutator#NONE} reproduce {@code GameConfig} exacto.
     */
    private final MatchRules rules;
    /**
     * Interruptores de mecánicas extra (F4, doc 16 §2): con {@code noise}
     * encendido los ruidos atraen guardias (M1) y con {@code surge} el Núcleo
     * se sobrecarga (M2). Lo inyecta la sala del servidor ({@code Room} los
     * conserva entre revanchas); el modo solo y los tests de dominio usan
     * {@link Features#NONE} (comportamiento exacto del PDF).
     */
    private final Features features;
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
    /**
     * Victoria del modo Extracción (RF-21/22, F3 fase 5): cuenta final por
     * los 10 cristales, robo en la bóveda, límite global y muerte súbita.
     * La tick-ea el {@link World} en su paso final y el servidor consulta
     * {@link ExtractionVictory#isFinished()} para emitir el {@code MatchEnd}
     * (la victoria la decide el servidor, regla de oro 1).
     */
    private final ExtractionVictory victory = new ExtractionVictory();
    private long tickCount;
    private float timeSeconds;
    private int nextProjectileId = 1;
    private int nextCrystalId = 1;
    /**
     * Contador de ids de guardias: empieza en 1 y tiene espacio de ids
     * propio (no comparte con los de los héroes en el {@code Snapshot},
     * que viajan en arreglos separados; mismo criterio que proyectiles y
     * cristales).
     */
    private int nextGuardId = 1;
    /** Contador de ids de trampas (mismo criterio de espacio propio). */
    private int nextTrapId = 1;
    /** Contador de ids de bonus (mismo criterio de espacio propio). */
    private int nextBonusId = 1;
    /**
     * Bonus sueltos en el mapa (RF-18): los suelta un bloque roto con
     * probabilidad {@link GameConfig#BONUS_DROP_CHANCE} y los retira la
     * recogida por colisión. {@code ArrayList} en orden de aparición: el
     * recorrido es determinista (regla de oro 4).
     */
    private final List<Bonus> bonuses = new ArrayList<>();
    /**
     * Bonus de duración activos por héroe (F3 fase 4, RF-19): el reloj de
     * caducidad vive aquí —el {@code World} manda los tiempos (regla de oro
     * 2)— y al vencer se llama a {@link Bonus#expire}. Un efecto a la vez
     * por héroe: un bonus de duración nuevo reemplaza al anterior.
     * {@code LinkedHashMap} en orden de recogida: recorrido determinista
     * (regla de oro 4).
     */
    private final Map<Integer, ActiveBonus> activeBonuses = new LinkedHashMap<>();
    /** Segundos desde el último intento de escalado de guardias (01 §4.5). */
    private float guardScaleTimer;
    /**
     * {@code true} si esta partida tiene guardias: lo pone
     * {@link #spawnInitialGuards()} (lo llama la sala del servidor al
     * empezar la partida). El modo solo no lo llama, así que no hay
     * guardias ni escalado.
     */
    private boolean guardsEnabled;
    /**
     * Id del héroe marcado como líder (F4 M4, doc 16 §M4), o {@code -1} si
     * nadie lo está. Lo actualiza {@link #updateLeaderMark()} cada tick con
     * el flag {@code leaderMark} prendido: mayor total (depositados +
     * unidades de peso cargadas) por encima de
     * {@link GameConfig#LEADER_MARK_TOTAL}; los empates dejan firme al
     * vigente (determinismo, regla de oro 4).
     */
    private int markedLeaderId = -1;

    /**
     * Crea el mundo con las reglas por defecto ({@link Mutator#NONE}: balance
     * idéntico a {@link GameConfig}). Lo usan el modo solo y los tests del
     * dominio, que no eligen mutador.
     *
     * @param map mapa cargado (el {@code World} copia su retícula y la hace
     *            suya: los bloques rotos y los muros del Saboteador viven en
     *            la copia)
     * @param random generador con semilla inyectada (determinismo)
     */
    public World(WorldMap map, Random random) {
        this(map, random, MatchRules.of(Mutator.NONE));
    }

    /**
     * @param map mapa cargado (el {@code World} copia su retícula y la hace
     *            suya: los bloques rotos y los muros del Saboteador viven en
     *            la copia)
     * @param random generador con semilla inyectada (determinismo)
     * @param rules reglas de balance de la partida (Strategy, doc 16 §M3): de
     *            dónde leen el balance el {@code World} y sus subsistemas
     *            ({@code EnergyCore}, {@code ExtractionVictory}, guardias,
     *            héroes) en vez de {@link GameConfig} directo
     * @throws NullPointerException si {@code rules} es null
     */
    public World(WorldMap map, Random random, MatchRules rules) {
        this(map, random, rules, Features.NONE);
    }

    /**
     * @param map mapa cargado (el {@code World} copia su retícula y la hace
     *            suya: los bloques rotos y los muros del Saboteador viven en
     *            la copia)
     * @param random generador con semilla inyectada (determinismo)
     * @param rules reglas de balance de la partida (Strategy, doc 16 §M3): de
     *            dónde leen el balance el {@code World} y sus subsistemas
     *            ({@code EnergyCore}, {@code ExtractionVictory}, guardias,
     *            héroes) en vez de {@link GameConfig} directo
     * @param features interruptores de mecánicas extra (F4, doc 16 §2): con
     *            {@code noise} apagado no hay ruidos (M1) y con {@code surge}
     *            apagado no hay sobrecargas (M2) — el juego exacto del PDF
     * @throws NullPointerException si {@code rules} o {@code features} son
     *                              null
     */
    public World(WorldMap map, Random random, MatchRules rules, Features features) {
        if (rules == null) {
            throw new NullPointerException("rules no puede ser null");
        }
        if (features == null) {
            throw new NullPointerException("features no puede ser null");
        }
        this.map = map;
        // map.grid() ya devuelve una copia privada (ver WorldMap): esta es la
        // retícula mutable que el World puede alterar (bloques rotos, muros).
        this.grid = map.grid();
        if (!features.barrels()) {
            // M6 (doc 16 §M6): sin el interruptor prendido los barriles que
            // el generador siembra vuelven a ser bloques comunes — el juego
            // exacto del PDF no ve barriles, y la cuadrícula que viaja en
            // MatchStart (construida de esta retícula) tampoco.
            stripBarrels();
        }
        this.heroes = new ArrayList<>();
        this.random = random;
        this.rules = rules;
        this.features = features;
        this.energyCore = map.core() == null ? null : new EnergyCore(map.core());
    }

    /**
     * @return las reglas de balance de la partida (Strategy, doc 16 §M3): los
     *         subsistemas leen de aquí los valores que cambia el mutador en
     *         vez de {@link GameConfig} directo.
     */
    public MatchRules rules() {
        return rules;
    }

    /**
     * @return los interruptores de mecánicas extra de la partida (F4, doc 16
     *         §2): los consultan {@code EnergyCore} (sobrecarga, M2) y las
     *         fuentes de ruido (M1) antes de actuar.
     */
    public Features features() {
        return features;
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
     * temporizadores, guardias —IA, movimiento, daño de contacto, escalado
     * y reaparición—, cámaras —cono giratorio y alerta, F4 M7—, trampas
     * —disparo y explosión—, proyectiles —ahora también golpean
     * guardias—, barriles —detonación y cadena, F4 M6—, muerte/respawn de
     * héroes, cristales —recogida y Núcleo—, depósito y, al final, la
     * victoria de Extracción (F3 fase 5, RF-21/22)).
     *
     * <p>Todas las fuentes de daño aplican {@code takeDamage} en su propio
     * paso; las muertes se procesan de forma centralizada
     * ({@link #updateHeroesLife()} para héroes, {@link #updateGuards} para
     * guardias), así un mismo tick puede matar y derramar sin estados a
     * medias.</p>
     *
     * @param dt duración del tick en segundos
     */
    public void tick(float dt) {
        timeSeconds += dt;
        for (Hero hero : heroes) {
            hero.tickTimers(dt);
            hero.update(dt, this);
        }
        updateGuards(dt);
        // M7 (F4, doc 16 §M7): las cámaras van después de los guardias —
        // una cámara nacida en este tick ya puede alertar a los guardias de
        // la lista del mismo tick (orden fijo y determinista).
        updateCameras(dt);
        updateTraps();
        for (Projectile projectile : projectiles) {
            projectile.update(dt, this);
        }
        projectiles.removeIf(p -> !p.isAlive());
        // M6 (F4, doc 16 §M6): los barriles detonan después de los
        // proyectiles — un disparo que rompe un barril en este tick lo
        // detona en este mismo tick (updateBarrels), no uno después.
        updateBarrels();
        updateHeroesLife();
        updateCrystals();
        updateBonuses();
        updateActiveBonuses(dt);
        updateDeposits();
        // M4 (F4, doc 16 §M4): la marca de líder se recalcula con los totales
        // del tick ya resueltos (recogidas y depósitos incluidos). Solo emite
        // eventos; no cambia la simulación.
        updateLeaderMark();
        if (energyCore != null) {
            energyCore.tick(dt, this);
        }
        // Fase 5 (RF-21/22): la victoria se evalúa al final del tick, con
        // los depósitos ya resueltos (updateDeposits) y el reloj del mundo
        // al día. Es el paso final del orden fijo (doc 02 §8).
        victory.update(this, dt);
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
        // S10 (F4 fase 5): la muerte se cuenta aquí, antes del respawn —
        // el héroe puede morir varias veces y cada cuenta viaja en el
        // MatchEnd (deathCount).
        hero.addDeath();
        emitEvent(new HeroDied(hero.id()));
        creditKill(hero);
        Vec2 deathSpot = hero.position();
        for (Crystal crystal : hero.drainInventory()) {
            crystal.release();
            crystal.setPosition(deathSpot);
            emitEvent(new CrystalDropped(crystal.id(), hero.id()));
        }
    }

    /**
     * Acredita la baja del héroe que acaba de morir (F3 fase 5, RF-21): si
     * su último atacante identificado es otro héroe que sigue en la
     * partida, se le suma una baja (viaja en las stats del {@code
     * MatchEnd}). El atacante puede irse de la partida (dormido que cumplió
     * su plazo): entonces la baja no se acredita a nadie. El suicidio
     * (atacante == víctima) tampoco acredita. Se limpia el rastro del
     * atacante para que la próxima muerte no arrastre deuda.
     */
    private void creditKill(Hero victim) {
        int attackerId = victim.lastAttackerId();
        victim.setLastAttackerId(-1);
        if (attackerId < 0 || attackerId == victim.id()) {
            return;
        }
        Hero attacker = findHero(attackerId);
        if (attacker != null) {
            attacker.addKill();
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
        // M5 (F4, doc 16 §M5): el depósito suma UNIDADES DE PESO, no
        // cristales — el cristal mayor vale 3. Con bigCrystal apagado todos
        // son normales y la cuenta es idéntica a la del PDF (CRYSTALS_TO_WIN
        // sigue contando 10 cristales normales).
        int units = 0;
        for (Crystal crystal : deposited) {
            units += crystal.kind();
        }
        hero.addDeposited(units);
        emitEvent(new CrystalDeposited(hero.id(), units));
    }

    // ------------------------------------------------------------------
    // Marca de líder (F4 M4, doc 16 §M4)
    // ------------------------------------------------------------------

    /**
     * Recalcula la marca de líder: el héroe con el mayor <b>total</b>
     * (depositados + unidades de peso cargadas, {@link #totalOf}) si ese
     * total es ≥ {@value GameConfig#LEADER_MARK_TOTAL}. Los demás ven una
     * flecha pulsante hacia él y él el ícono «Marcado» (display del cliente;
     * aquí solo se decide y se emite el evento — regla de oro 1).
     *
     * <p>Reglas (doc 16 §M4): se <b>mantiene</b> mientras nadie la supere de
     * forma estricta (los empates dejan firme al vigente: determinismo,
     * regla de oro 4) y su total siga en el umbral; se <b>cancela</b>
     * ({@link LeaderCleared}) cuando baja del umbral —derramó cristales al
     * morir— o se queda sin nadie que la cumpla. Si la marca pasa a otro en
     * el mismo tick se emite {@code LeaderCleared} seguido del
     * {@link LeaderMarked} del nuevo (el cliente sobrescribe el id). Si el
     * líder se va de la partida (dormido retirado) se recalcula con los que
     * quedan. Gateado por {@code features.leaderMark()}: con el flag apagado
     * no hay marca ni eventos (PDF exacto).</p>
     */
    private void updateLeaderMark() {
        if (!features.leaderMark()) {
            return;
        }
        Hero current = markedLeaderId < 0 ? null : findHero(markedLeaderId);
        if (current != null && totalOf(current) < GameConfig.LEADER_MARK_TOTAL) {
            current = null; // bajó del umbral: la marca se cancela
        }
        // Candidato: el vigente (si sigue cumpliendo) o el de mayor total.
        // Comparación estricta: un retador necesita superarlo de verdad.
        Hero best = current;
        int bestTotal = current == null ? -1 : totalOf(current);
        for (Hero hero : heroes) {
            int total = totalOf(hero);
            if (total > bestTotal) {
                best = hero;
                bestTotal = total;
            }
        }
        if (best == null || bestTotal < GameConfig.LEADER_MARK_TOTAL) {
            if (markedLeaderId >= 0) {
                emitEvent(new LeaderCleared());
            }
            markedLeaderId = -1;
            return;
        }
        if (best.id() != markedLeaderId) {
            boolean cambio = markedLeaderId >= 0;
            markedLeaderId = best.id();
            if (cambio) {
                emitEvent(new LeaderCleared());
            }
            emitEvent(new LeaderMarked(best.id()));
        }
    }

    /**
     * Total de un héroe para la marca de líder (doc 16 §M4): cristales
     * depositados + unidades de peso todavía cargadas.
     */
    private static int totalOf(Hero hero) {
        return hero.depositedCount() + hero.weightUnits();
    }

    /**
     * @return id del héroe marcado como líder (F4 M4), o {@code -1} si
     *         nadie lo está (flag apagado, nadie en el umbral o partida sin
     *         héroes que cumplir)
     */
    public int markedLeaderId() {
        return markedLeaderId;
    }

    // ------------------------------------------------------------------
    // Guardias de seguridad (RF-07…09, fase 3 de F3, diseño de 05)
    // ------------------------------------------------------------------

    /**
     * Coloca los guardias iniciales de la partida: uno por cada casilla
     * {@code 'G'} del mapa ({@value GameConfig#GUARD_INITIAL_COUNT} en los
     * mapas generados y en {@code vault01}), cada uno con su ruta de
     * patrulla calculada desde el mapa (3.11).
     *
     * <p>Lo llama la sala del servidor explícitamente al empezar la
     * partida (no en el constructor: los tests del dominio crean mundos
     * sin guardias y no deben cambiar de comportamiento). El <b>modo solo
     * no llama a este método</b>: sin guardias, la partida solo-Java es un
     * mapa de práctica (decisión de F3 fase 3, {@code docs/decisiones.md}).
     * Es idempotente: llamarla dos veces no duplica guardias.</p>
     */
    public void spawnInitialGuards() {
        if (guardsEnabled) {
            return;
        }
        guardsEnabled = true;
        for (Vec2 cell : map.guardSpawns()) {
            spawnGuardAt(cell);
        }
    }

    /**
     * Crea un guardia en una casilla del mapa (centro de casilla) con su
     * ruta de patrulla calculada desde el mapa generado (3.11). Lo usan
     * {@link #spawnInitialGuards()} y el escalado ({@link #scaleGuards}).
     *
     * @param cell casilla de aparición (coordenadas de casilla o centro)
     */
    private void spawnGuardAt(Vec2 cell) {
        spawnGuardAt(cell, false);
    }

    /**
     * Crea un guardia o un sabueso (F4 M7, doc 16 §M7) en una casilla. El
     * sabueso es la subclase {@link Sabueso}: misma ruta y máquina de
     * estados, detección y números propios.
     *
     * @param cell    casilla de aparición (coordenadas de casilla o centro)
     * @param sabueso true para soltar un sabueso en vez de un guardia común
     */
    private void spawnGuardAt(Vec2 cell, boolean sabueso) {
        Vec2 center = new Vec2((int) Math.floor(cell.x()) + 0.5f,
                (int) Math.floor(cell.y()) + 0.5f);
        PatrolRoute route = PatrolRoute.compute(map, center, random);
        if (sabueso) {
            guards.add(new Sabueso(nextGuardId++, center, center, route, map));
        } else {
            guards.add(new Guard(nextGuardId++, center, center, route, map));
        }
    }

    /**
     * Paso de guardias del tick: escala la fuerza cada
     * {@value GameConfig#GUARD_SCALE_INTERVAL_SECONDS} s (hasta
     * {@value GameConfig#GUARD_MAX_COUNT} en total, 01 §4.5), procesa las
     * muertes (cuenta de reaparición de
     * {@value GameConfig#GUARD_RESPAWN_SECONDS} s, 05 §5) y corre la IA de
     * los guardias vivos (estados, movimiento, daño de contacto). El
     * orden es el de registro (determinista, regla de oro 4).
     *
     * @param dt segundos del tick
     */
    private void updateGuards(float dt) {
        scaleGuards(dt);
        for (Guard guard : guards) {
            guard.update(dt, this); // tickTimers + IA (los muertos solo tick)
            if (!guard.isAlive() && !guard.isDead()) {
                guard.beginDeath(); // muerte procesada: arranca la cuenta
            } else if (guard.isDead() && guard.respawnSecondsLeft() <= 0f) {
                guard.respawn(); // vuelve al punto de patrulla con HP completo
            }
        }
    }

    /**
     * Escalado de guardias (01 §4.5): cada
     * {@value GameConfig#GUARD_SCALE_INTERVAL_SECONDS} s entra un guardia
     * más, hasta {@value GameConfig#GUARD_MAX_COUNT} en total. Los
     * guardias extra reaparecen en casillas calculadas lejos de spawns,
     * Núcleo y zonas ({@link GuardSpawner}, fix de 05 §6). Solo corre si
     * la partida tiene guardias ({@link #spawnInitialGuards()}): el modo
     * solo no escala.
     *
     * @param dt segundos del tick
     */
    private void scaleGuards(float dt) {
        if (!guardsEnabled || guards.size() >= GameConfig.GUARD_MAX_COUNT) {
            return; // el modo solo no escala; con el tope lleno, nada que hacer
        }
        guardScaleTimer += dt;
        if (guardScaleTimer < GameConfig.GUARD_SCALE_INTERVAL_SECONDS) {
            return;
        }
        // Se resetea tanto si se agregó como si no: un fallo (sin casillas
        // candidatas) reintenta en el próximo intervalo, no cada tick.
        guardScaleTimer = 0f;
        List<Vec2> occupied = new ArrayList<>();
        for (Guard guard : guards) {
            occupied.add(guard.position());
        }
        Vec2 cell = GuardSpawner.extraSpawn(this, random, occupied);
        if (cell != null) {
            // M7 (F4, doc 16 §M7): pasados los 3 min de reloj de mundo
            // entran sabuesos — el escalado respeta su intervalo y tope de
            // siempre; con el flag guardVariety apagado, guardias comunes.
            boolean sabueso = features.guardVariety()
                    && timeSeconds >= GameConfig.SABUESO_AFTER_SECONDS;
            spawnGuardAt(cell, sabueso);
        }
    }

    /** @return los guardias de la partida (orden de aparición, solo lectura). */
    public List<Guard> guards() {
        return List.copyOf(guards);
    }

    /**
     * Coloca las cámaras de seguridad del mapa (F4 M7, doc 16 §M7): una por
     * cada casilla {@code 'K'} del mapa, desde el inicio de la partida. Lo
     * llama la sala del servidor cuando el flag {@code guardVariety} está
     * prendido (el modo solo no spawna cámaras: sin guardias no hay quién
     * alertar). Es idempotente, igual que {@link #spawnInitialGuards()}.
     */
    public void spawnCameras() {
        if (camerasSpawned) {
            return;
        }
        camerasSpawned = true;
        for (Vec2 cell : map.cameraSpawns()) {
            Vec2 center = new Vec2((int) Math.floor(cell.x()) + 0.5f,
                    (int) Math.floor(cell.y()) + 0.5f);
            cameras.add(new Camera(nextCameraId++, center));
        }
    }

    /** @return las cámaras de la partida (orden de aparición, solo lectura). */
    public List<Camera> cameras() {
        return List.copyOf(cameras);
    }

    /**
     * Paso de cámaras del tick (F4 M7): cada cámara gira su cono y puede
     * alertar a los guardias cercanos. El orden es de aparición
     * (determinista, regla de oro 4); la detección la decide la cámara, la
     * reacción la toman los guardias (Búsqueda).
     *
     * @param dt segundos del tick
     */
    private void updateCameras(float dt) {
        for (Camera camera : cameras) {
            camera.update(dt, this);
        }
    }

    /**
     * Guardia cuyo AABB toca el segmento (x0,y0)→(x1,y1) (colisión por
     * barrido del proyectil, fase 3), o {@code null}. Sin exclusión de
     * dueño: los guardias no disparan, así que sus proyectiles no existen.
     */
    public Guard guardOnSegment(float x0, float y0, float x1, float y1) {
        for (Guard guard : guards) {
            if (guard.isAlive() && guard.bounds().intersectsSegment(x0, y0, x1, y1)) {
                return guard;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Ruido (F4 M1, doc 16 §M1): disparos, embestidas, trampas y bloques
    // rotos hacen ruido que atrae a los guardias. Detrás del interruptor
    // noise de Features: apagado, nada de esto corre (PDF exacto).
    // ------------------------------------------------------------------

    /**
     * Emite un ruido en un punto (F4 M1): publica el evento
     * {@link NoiseEmitted} (el cliente dibuja ondas tenues —solo display—) y
     * lleva a <b>Búsqueda</b> a los guardias vivos que estén a
     * {@code baseRadius * rules.noiseMul()} casillas <b>por camino</b> (un
     * BFS; los muros bloquean el sonido, así que un disparo al otro lado de
     * una pared no alerta a nadie). El mutador OIDO_FINE duplica el radio
     * ({@link ve.ucab.crystalheist.rules.MatchRules#noiseMul()}).
     *
     * <p>Cada guardia reacciona como máximo cada
     * {@value GameConfig#GUARD_NOISE_REACTION_COOLDOWN_SECONDS} s (lo aplica
     * {@link Guard#hearNoise}); el orden de reacción es el de registro
     * (determinista, regla de oro 4).</p>
     *
     * <p>M7 (F4, doc 16 §M7): cada guardia compara la distancia contra su
     * propio umbral —{@code baseRadius * noiseMul * noiseSensitivity()}—:
     * el sabueso oye a ×{@value GameConfig#SABUESO_SENSE_RADIUS_MUL} del
     * radio; el guardia común, ×1.</p>
     *
     * @param heroId     héroe autor del ruido ({@code 0} = entorno)
     * @param point      punto del ruido (posición en casillas flotantes)
     * @param baseRadius radio base en casillas por camino (tabla doc 16 §M1)
     * @param source     código de fuente ({@link GameConfig#NOISE_SOURCE_SHOT}
     *                   …{@link GameConfig#NOISE_SOURCE_BLOCK})
     */
    public void emitNoise(int heroId, Vec2 point, int baseRadius, int source) {
        if (!features.noise()) {
            return; // interruptor apagado: el juego es el exacto del PDF
        }
        int col = (int) Math.floor(point.x());
        int row = (int) Math.floor(point.y());
        float radius = baseRadius * rules.noiseMul();
        emitEvent(new NoiseEmitted(heroId, col, row, Math.round(radius), source));
        if (guards.isEmpty()) {
            return; // el modo solo no tiene guardias: el ruido no llega a nadie
        }
        int[][] dist = noiseDistances(col, row);
        for (Guard guard : guards) {
            int gcol = (int) Math.floor(guard.position().x());
            int grow = (int) Math.floor(guard.position().y());
            if (!map.inBounds(gcol, grow)) {
                continue;
            }
            int d = dist[grow][gcol];
            if (d >= 0 && d <= radius * guard.noiseSensitivity()) {
                guard.hearNoise(point); // el «?» del cliente nace del snapshot
            }
        }
    }

    /**
     * BFS de oídos (F4 M1): distancia mínima por camino (en casillas
     * transitables de la retícula <b>viva</b> —un bloque ya roto deja pasar
     * el sonido—) desde {@code (col, row)}; {@code -1} si no se alcanza. La
     * casilla del ruido vale 0. Vecinos en orden fijo N→E→S→O
     * (determinismo).
     *
     * <p>Sin corte por radio desde F4 M7 (doc 16 §M7): cada guardia
     * compara su distancia contra su propio umbral
     * ({@code radio * noiseMul * noiseSensitivity()}), así el sabueso
     * (×1.5) oye más lejos sin un segundo BFS.</p>
     *
     * @param col columna de la casilla del ruido
     * @param row fila de la casilla del ruido
     * @return {@code dist[fila][columna]}: pasos por camino o -1
     */
    private int[][] noiseDistances(int col, int row) {
        int rows = grid.length;
        int cols = grid[0].length;
        int[][] dist = new int[rows][cols];
        for (int[] fila : dist) {
            Arrays.fill(fila, -1);
        }
        if (col < 0 || col >= cols || row < 0 || row >= rows) {
            return dist;
        }
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        dist[row][col] = 0;
        queue.add(new int[] {col, row});
        int[] dc = {0, 1, 0, -1}; // N, E, S, O (orden fijo)
        int[] dr = {-1, 0, 1, 0};
        while (!queue.isEmpty()) {
            int[] actual = queue.poll();
            for (int k = 0; k < 4; k++) {
                int nc = actual[0] + dc[k];
                int nr = actual[1] + dr[k];
                if (!map.inBounds(nc, nr) || dist[nr][nc] >= 0) {
                    continue;
                }
                if (!isWalkable(nc, nr)) {
                    continue; // el muro bloquea el sonido (doc 16 §M1)
                }
                dist[nr][nc] = dist[actual[1]][actual[0]] + 1;
                queue.add(new int[] {nc, nr});
            }
        }
        return dist;
    }

    /**
     * Alerta forzada a todos los guardias vivos hacia un punto (F4 M2, doc
     * 16 §M2): la sobrecarga del Núcleo los manda a <b>Búsqueda</b> hacia el
     * centro ignorando la espera de ruidos (alarma global de la partida).
     *
     * @param point punto hacia el que buscar (el centro del Núcleo)
     */
    public void alertGuardsToPoint(Vec2 point) {
        for (Guard guard : guards) {
            if (guard.isAlive()) {
                guard.alertTo(point);
            }
        }
    }

    // ------------------------------------------------------------------
    // Trampas explosivas del Saboteador (RF-06c, RF-16, ambig. 4 de 01 §3)
    // ------------------------------------------------------------------

    /**
     * Intenta colocar una trampa explosiva en la casilla del propio
     * Saboteador (fase 3 de F3): se activa cuando un <b>rival o un
     * guardia</b> entra en ella (el dueño nunca la dispara). Rechaza sin
     * desalojo al llegar al tope de
     * {@value GameConfig#TRAP_MAX_ACTIVE} activas, igual que los muros.
     *
     * @param hero el Saboteador dueño (la trampa nace en su casilla)
     * @return true si la trampa se colocó
     */
    public boolean tryPlaceTrap(Hero hero) {
        if (traps.size() >= GameConfig.TRAP_MAX_ACTIVE) {
            return false; // tope lleno: rechazo sin desalojo (como los muros)
        }
        int col = (int) Math.floor(hero.position().x());
        int row = (int) Math.floor(hero.position().y());
        if (!isWalkable(col, row)) {
            return false; // degenerado: el héroe no está sobre piso
        }
        traps.add(new Trap(nextTrapId++, hero.id(), col, row));
        emitEvent(new TrapPlaced(hero.id(), col, row));
        return true;
    }

    /**
     * Paso de trampas del tick: una trampa se activa si un rival vivo o un
     * guardia vivo está en su casilla; entonces explota. Se itera sobre
     * una copia porque la explosión retira trampas de la lista.
     */
    private void updateTraps() {
        for (Trap trap : List.copyOf(traps)) {
            if (trapTriggered(trap)) {
                explodeTrap(trap);
            }
        }
    }

    /** @return true si un rival vivo o un guardia vivo pisa la casilla de la trampa. */
    private boolean trapTriggered(Trap trap) {
        int col = trap.col();
        int row = trap.row();
        for (Hero hero : heroes) {
            if (hero.id() != trap.ownerHeroId() && hero.isAlive()
                    && (int) Math.floor(hero.position().x()) == col
                    && (int) Math.floor(hero.position().y()) == row) {
                return true;
            }
        }
        for (Guard guard : guards) {
            if (guard.isAlive()
                    && (int) Math.floor(guard.position().x()) == col
                    && (int) Math.floor(guard.position().y()) == row) {
                return true;
            }
        }
        return false;
    }

    /**
     * Explota una trampa (RF-16): emite {@link TrapExploded}, la retira y
     * aplica {@value GameConfig#TRAP_DAMAGE} de daño a todos los héroes
     * vivos dentro del radio {@value GameConfig#TRAP_RADIUS} <b>salvo su
     * dueño</b>, y a los guardias vivos dentro del radio (05 §5: sí dañan
     * guardias; los abatidos reaparecen en su punto de patrulla a los
     * {@value GameConfig#GUARD_RESPAWN_SECONDS} s).
     *
     * @param trap la trampa que explotó
     */
    private void explodeTrap(Trap trap) {
        traps.remove(trap);
        emitEvent(new TrapExploded(trap.col(), trap.row()));
        // M1 (F4, doc 16 §M1): la explosión es el ruido más fuerte (radio
        // 10 casillas por camino); el autor es el dueño de la trampa.
        emitNoise(trap.ownerHeroId(), trap.center(), GameConfig.NOISE_RADIUS_TRAP,
                GameConfig.NOISE_SOURCE_TRAP);
        Vec2 center = trap.center();
        // M8 (doc 16 §M8): el daño con trampas se acredita aparte al dueño
        // («El Artificiero», distinto del damageDealt general). Los barriles
        // explosivos (M6, fase 9) acreditarán el mismo contador.
        Hero owner = findHero(trap.ownerHeroId());
        for (Hero hero : heroes) {
            if (hero.id() == trap.ownerHeroId() || !hero.isAlive()) {
                continue;
            }
            if (center.distanceTo(hero.position()) <= GameConfig.TRAP_RADIUS) {
                // F3 fase 5: la trampa atribuye el golpe a su dueño (el
                // Saboteador) para acreditar la baja si mata (RF-21). El
                // dueño ya fue excluido arriba, así que la víctima es rival.
                hero.takeDamage(GameConfig.TRAP_DAMAGE, trap.ownerHeroId());
                emitEvent(new HeroDamaged(hero.id(), GameConfig.TRAP_DAMAGE));
                // S10 (F4 fase 5): el golpe de la trampa cuenta para la
                // pantalla final del dueño. Mismo criterio que el evento
                // de arriba: se conta el golpe que alcanza, no la
                // mitigación (escudo o invulnerabilidad).
                creditDamage(trap.ownerHeroId(), GameConfig.TRAP_DAMAGE);
                if (owner != null) {
                    owner.addTrapDamage(GameConfig.TRAP_DAMAGE);
                }
            }
        }
        for (Guard guard : guards) {
            if (guard.isAlive()
                    && center.distanceTo(guard.position()) <= GameConfig.TRAP_RADIUS) {
                guard.takeDamage(GameConfig.TRAP_DAMAGE);
                // Sin evento GuardDamaged: no está en el catálogo de 02 §6;
                // la muerte del guardia se procesa en el próximo updateGuards.
            }
        }
    }

    /** @return las trampas activas (orden de colocación, solo lectura). */
    public List<Trap> traps() {
        return List.copyOf(traps);
    }

    /**
     * Acredita daño infligido a un rival (F4 fase 5, S10): lo suma al
     * héroe atacante para las stats del {@code MatchEnd}. Lo llama el
     * proyectil que alcanza a una víctima y la trampa que explota cerca
     * de un rival. El daño de guardias no pasa por aquí: no hay héroe
     * atacante que lo acredite.
     *
     * @param attackerId id del héroe atacante (si no existe, no acredita)
     * @param amount daño del golpe que alcanzó
     */
    public void creditDamage(int attackerId, int amount) {
        Hero attacker = findHero(attackerId);
        if (attacker != null) {
            attacker.addDamageDealt(amount);
        }
    }

    /**
     * Reloj de la partida en segundos acumulados (regla de oro 4: los
     * cooldowns se miden contra este reloj, no contra el sistema).
     */
    public float now() {
        return timeSeconds;
    }

    /**
     * @return la victoria de Extracción de la partida (RF-21/22, F3 fase
     *         5): cuenta final, robo en la bóveda, límite global y muerte
     *         súbita. El servidor la consulta para emitir el {@code
     *         MatchEnd} cuando {@link ExtractionVictory#isFinished()}.
     */
    public ExtractionVictory victory() {
        return victory;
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
        // M1 (F4, doc 16 §M1): el disparo hace ruido —los guardias a ≤6
        // casillas por camino lo oyen (los muros bloquean) y pasan a
        // Búsqueda hacia el punto. Interruptor noise de Features.
        emitNoise(hero.id(), hero.position(), GameConfig.NOISE_RADIUS_SHOT,
                GameConfig.NOISE_SOURCE_SHOT);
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
        return addCrystal(position, false);
    }

    /**
     * Crea un cristal de sobrecarga (F4 M2, doc 16 §M2): igual que
     * {@link #spawnCrystal} pero marcado con {@link Crystal#markSurge()} —
     * <b>no cuenta para el tope de cristales sueltos</b>
     * ({@link #looseCrystalCountExcludingSurge()}), así la ráfaga nunca tapa
     * al generador normal del Núcleo. Lo usa {@link EnergyCore} al disparar
     * la sobrecarga.
     *
     * @param position posición de nacimiento en casillas flotantes
     * @return el cristal creado (marcado como de sobrecarga)
     */
    public Crystal spawnSurgeCrystal(Vec2 position) {
        return addCrystal(position, true);
    }

    private Crystal addCrystal(Vec2 position, boolean surge) {
        Crystal crystal = new Crystal(nextCrystalId++, position);
        if (surge) {
            crystal.markSurge();
        }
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
     * Cristales sueltos que <b>ocupan plaza</b> del tope del Núcleo (F4 M2):
     * los normales, sin los de la ráfaga de sobrecarga (doc 16 §M2: «no
     * cuentan para el tope de cristales sueltos»). Lo usa el check de tope
     * de {@link EnergyCore}; {@link #looseCrystalCount()} sigue contando
     * todos (el snapshot y los tests ven la realidad completa).
     *
     * @return cristales sueltos no-de-sobrecarga en el mapa
     */
    public int looseCrystalCountExcludingSurge() {
        int count = 0;
        for (Crystal crystal : crystals) {
            if (crystal.isLoose() && !crystal.isSurge()) {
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
     * Salto corto (F4 M9, doc 16 §M9): ejecuta la esquiva del héroe. El
     * servidor valida todo (regla 1 de {@code AGENTS.md}): el interruptor
     * {@code dash} encendido, el héroe vivo, que <b>no sea Tanque</b> (su
     * embestida es su versión del dash) y que el cooldown del héroe haya
     * vencido ({@link Hero#tryDash}). No otorga invulnerabilidad (doc 16
     * §M9) y la distancia se acorta con el peso ({@code Hero#tryDash}).
     *
     * @param heroId id del héroe
     * @return true si el dash se ejecutó
     */
    public boolean dash(int heroId) {
        if (!features.dash()) {
            return false; // interruptor apagado: el juego es el exacto del PDF
        }
        Hero hero = hero(heroId);
        if (hero.heroClass() == HeroClass.TANK) {
            return false; // doc 16 §M9: el Tanque no lo tiene
        }
        return hero.tryDash(this);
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
     *
     * @param area rectángulo de barrido de la embestida
     * @param breakerId id del Tanque que embiste (S10, F4 fase 5: los
     *                  bloques rotos se le acreditan)
     */
    public void breakDestructibleBlocksIn(Rect area, int breakerId) {
        int minCol = (int) Math.floor(area.x());
        int maxCol = (int) Math.floor(area.x() + area.width());
        int minRow = (int) Math.floor(area.y());
        int maxRow = (int) Math.floor(area.y() + area.height());
        for (int row = minRow; row <= maxRow; row++) {
            for (int col = minCol; col <= maxCol; col++) {
                destroyBlockAt(col, row, breakerId);
            }
        }
    }

    /**
     * Rompe el bloque destructible de la casilla (lo convierte en piso, emite
     * {@link BlockDestroyed} y, con probabilidad {@link
     * GameConfig#BONUS_DROP_CHANCE}, suelta un bonus en ella — RF-18). Es la
     * única puerta de rotura de bloques: la usan el proyectil que agota el HP
     * del crate y la embestida del Tanque, así el drop vive en un solo sitio.
     * Un barril explosivo (F4 M6) no se rompe: agenda su detonación.
     *
     * @param col columna de la casilla
     * @param row fila de la casilla
     * @param breakerId id del héroe que rompió el bloque (S10, F4 fase 5:
     *                  se le acredita en {@code blocksBroken}; un id que no
     *                  exista —entorno, prueba— no acredita a nadie)
     * @return true si la casilla tenía un bloque y quedó rota (o detonó)
     */
    public boolean destroyBlockAt(int col, int row, int breakerId) {
        if (!map.inBounds(col, row) || !grid[row][col].isDestructible()) {
            return false;
        }
        if (grid[row][col] instanceof ExplosiveBarrel) {
            // M6 (F4, doc 16 §M6): el barril no se «rompe», detona. La
            // explosión corre en updateBarrels (mismo tick si ya pasó ese
            // paso, si no el siguiente); dedup por casilla contra la cadena.
            scheduleBarrelExplosion(col, row, breakerId, 0f);
            return true;
        }
        grid[row][col] = FloorTile.INSTANCE;
        emitEvent(new BlockDestroyed(col, row));
        // M1 (F4, doc 16 §M1): romper el bloque también hace ruido (radio
        // 5 casillas por camino); el autor es quien lo rompió (0 = entorno).
        emitNoise(breakerId, new Vec2(col + 0.5f, row + 0.5f),
                GameConfig.NOISE_RADIUS_BLOCK, GameConfig.NOISE_SOURCE_BLOCK);
        Hero breaker = findHero(breakerId);
        if (breaker != null) {
            breaker.addBlockBroken();
        }
        if (random.nextFloat() < GameConfig.BONUS_DROP_CHANCE) {
            dropBonusAt(col, row);
        }
        return true;
    }

    /**
     * Agenda la detonación de un barril (F4 M6, doc 16 §M6). Si la casilla
     * ya tiene una detonación pendiente no se agenda otra: dos impactos en
     * el mismo tick (o la cadena que roza un barril agendado) detonan una
     * sola vez.
     *
     * @param col          columna del barril
     * @param row          fila del barril
     * @param breakerId    id del héroe que rompió el barril primero (la
     *                     cadena acredita al mismo; 0 = entorno)
     * @param delaySeconds segundos de retraso (0 = en cuanto corra
     *                     {@link #updateBarrels}; los vecinos encadenan con
     *                     {@value GameConfig#BARREL_CHAIN_DELAY_SECONDS})
     */
    private void scheduleBarrelExplosion(int col, int row, int breakerId,
            float delaySeconds) {
        for (PendingBarrel pending : pendingBarrels) {
            if (pending.col() == col && pending.row() == row) {
                return; // ya pendiente: sin doble detonación
            }
        }
        pendingBarrels.add(
                new PendingBarrel(col, row, breakerId, timeSeconds + delaySeconds));
    }

    /**
     * Paso de barriles del tick (F4 M6): detona los pendientes cuya hora
     * llegó, en orden de agenda (determinista, regla de oro 4). Las cadenas
     * agendadas durante la detonación quedan para los ticks siguientes
     * ({@value GameConfig#BARREL_CHAIN_DELAY_SECONDS} de retraso visible).
     */
    private void updateBarrels() {
        if (pendingBarrels.isEmpty()) {
            return;
        }
        List<PendingBarrel> due = new ArrayList<>();
        Iterator<PendingBarrel> it = pendingBarrels.iterator();
        while (it.hasNext()) {
            PendingBarrel pending = it.next();
            if (timeSeconds >= pending.atSeconds()) {
                due.add(pending);
                it.remove();
            }
        }
        for (PendingBarrel pending : due) {
            explodeBarrel(pending.col(), pending.row(), pending.breakerId());
        }
    }

    /**
     * Detona un barril (F4 M6, doc 16 §M6): la casilla queda piso, emite
     * {@link BarrelExploded}, hace el ruido más fuerte (radio 10, M1; autor
     * quien lo rompió), aplica {@value GameConfig#BARREL_DAMAGE} de daño a
     * todos los vivos dentro del radio {@value GameConfig#BARREL_RADIUS} —
     * <b>incluido quien disparó</b>— y rompe los bloques destructibles de
     * los 8 vecinos: los barriles encadenan con
     * {@value GameConfig#BARREL_CHAIN_DELAY_SECONDS} de retraso y los bloques
     * comunes se rompen por la puerta única ({@link #destroyBlockAt}).
     *
     * <p>M8 (doc 16 §M8): el daño a rivales se acredita en
     * {@code damageDealt} y en el contador {@code trapDamage} del rompedor
     * («El Artificiero» — mismo contador que las trampas, ver
     * {@link #explodeTrap}). El daño propio no se acredita: es un suicidio,
     * no una baja atribuida.</p>
     *
     * @param col       columna de la casilla del barril
     * @param row       fila de la casilla del barril
     * @param breakerId id del héroe que rompió el barril (0 = entorno)
     */
    private void explodeBarrel(int col, int row, int breakerId) {
        if (!map.inBounds(col, row) || !(grid[row][col] instanceof ExplosiveBarrel)) {
            return; // defensivo: la casilla ya no es un barril
        }
        grid[row][col] = FloorTile.INSTANCE;
        emitEvent(new BarrelExploded(col, row));
        Vec2 center = new Vec2(col + 0.5f, row + 0.5f);
        emitNoise(breakerId, center, GameConfig.NOISE_RADIUS_TRAP,
                GameConfig.NOISE_SOURCE_TRAP);
        Hero breaker = findHero(breakerId);
        for (Hero hero : heroes) {
            if (!hero.isAlive()
                    || center.distanceTo(hero.position()) > GameConfig.BARREL_RADIUS) {
                continue;
            }
            boolean self = hero.id() == breakerId;
            // Sin atacante identificado en el daño propio (lastAttackerId
            // queda limpio: un suicidio no es una baja de nadie, RF-21).
            hero.takeDamage(GameConfig.BARREL_DAMAGE,
                    self || breakerId < 1 ? -1 : breakerId);
            emitEvent(new HeroDamaged(hero.id(), GameConfig.BARREL_DAMAGE));
            if (!self) {
                creditDamage(breakerId, GameConfig.BARREL_DAMAGE);
                if (breaker != null) {
                    breaker.addTrapDamage(GameConfig.BARREL_DAMAGE);
                }
            }
        }
        for (Guard guard : guards) {
            if (guard.isAlive()
                    && center.distanceTo(guard.position()) <= GameConfig.BARREL_RADIUS) {
                guard.takeDamage(GameConfig.BARREL_DAMAGE);
                // Sin evento GuardDamaged: no está en el catálogo de 02 §6
                // (mismo criterio que la trampa en explodeTrap).
            }
        }
        // Los 8 vecinos están a distancia √2 ≈ 1.41 ≤ radio 1.5: barriles →
        // cadena agendada; bloques comunes → rotura inmediata por la puerta
        // única (acreditada al rompedor original de la cadena).
        for (int dr = -1; dr <= 1; dr++) {
            for (int dc = -1; dc <= 1; dc++) {
                if (dr == 0 && dc == 0) {
                    continue;
                }
                int c = col + dc;
                int r = row + dr;
                if (map.inBounds(c, r) && grid[r][c] instanceof ExplosiveBarrel) {
                    scheduleBarrelExplosion(c, r, breakerId,
                            GameConfig.BARREL_CHAIN_DELAY_SECONDS);
                } else {
                    destroyBlockAt(c, r, breakerId);
                }
            }
        }
    }

    /**
     * Convierte los barriles explosivos de la retícula en bloques comunes
     * (F4 M6): con el interruptor {@code barrels} apagado el juego es el
     * exacto del PDF y los barriles del generador no deben existir. El HP
     * del bloque devuelto es el del bloque original que el barril reemplazó.
     */
    private void stripBarrels() {
        for (int row = 0; row < grid.length; row++) {
            for (int col = 0; col < grid[row].length; col++) {
                if (grid[row][col] instanceof ExplosiveBarrel) {
                    grid[row][col] = new DestructibleBlock(GameConfig.CRATE_HP);
                }
            }
        }
    }

    /**
     * Una detonación de barril en agenda (F4 M6, doc 16 §M6): la casilla,
     * quién rompió el barril (la cadena acredita al mismo) y el reloj de
     * mundo en que detona.
     *
     * @param col       columna de la casilla
     * @param row       fila de la casilla
     * @param breakerId id del héroe que rompió el barril (0 = entorno)
     * @param atSeconds reloj de mundo ({@link #now()}) en que detona
     */
    private record PendingBarrel(int col, int row, int breakerId, float atSeconds) {
    }

    /**
     * Suelta un bonus de tipo al azar en el centro de la casilla (lo usa
     * {@link #destroyBlockAt}; el tipo lo elige el {@link Random} inyectado).
     *
     * @param col columna de la casilla
     * @param row fila de la casilla
     * @return el bonus creado y registrado
     */
    public Bonus dropBonusAt(int col, int row) {
        Bonus bonus = BonusFactory.create(random, nextBonusId++,
                new Vec2(col + 0.5f, row + 0.5f));
        bonuses.add(bonus);
        emitEvent(new BonusSpawned(bonus.id(), bonus.typeCode()));
        return bonus;
    }

    /**
     * Recoge los bonus que un héroe vivo pisa (RF-19): colisión AABB entre el
     * hitbox del héroe y el del bonus, en orden de lista (determinista). El
     * efecto se aplica por polimorfismo ({@link Bonus#apply}); los de
     * duración quedan activos en el héroe hasta caducar en su {@code
     * tickTimers}.
     */
    private void updateBonuses() {
        Iterator<Bonus> it = bonuses.iterator();
        while (it.hasNext()) {
            Bonus bonus = it.next();
            for (Hero hero : heroes) {
                if (hero.isAlive() && hero.bounds().intersects(bonus.bounds())) {
                    bonus.apply(hero);
                    if (bonus.getDuration() > 0f) {
                        // Un bonus de duración reemplaza al activo del héroe
                        // (un efecto a la vez): el anterior se revierte ya.
                        ActiveBonus previous = activeBonuses.get(hero.id());
                        if (previous != null) {
                            previous.bonus.expire(hero);
                        }
                        activeBonuses.put(hero.id(),
                                new ActiveBonus(bonus, bonus.getDuration()));
                    }
                    it.remove();
                    emitEvent(new BonusPicked(hero.id(), bonus.typeCode()));
                    break;
                }
            }
        }
    }

    /**
     * Caduca los bonus de duración activos (F3 fase 4): decrementa su reloj y
     * llama a {@link Bonus#expire} al vencer. El reloj vive aquí (el
     * {@code World} manda los tiempos); el héroe solo guarda el estado
     * resultante. El recorrido usa el {@link LinkedHashMap} (orden de
     * recogida, determinista — regla de oro 4).
     *
     * @param dt duración del tick en segundos
     */
    private void updateActiveBonuses(float dt) {
        Iterator<Map.Entry<Integer, ActiveBonus>> it =
                activeBonuses.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, ActiveBonus> entry = it.next();
            ActiveBonus active = entry.getValue();
            active.secondsLeft -= dt;
            Hero hero = findHero(entry.getKey());
            if (hero == null) {
                it.remove(); // el héroe se fue: el efecto se pierde sin estado
                continue;
            }
            // M8 (doc 16 §M8): el tiempo con Camuflaje activo se acumula al
            // héroe («El Fantasma»). Cuenta el tick completo: el bonus
            // caduca al final del tick (expire justo abajo).
            if (active.bonus.typeCode() == Bonus.CODE_CAMOUFLAGE) {
                hero.addCamoSeconds(dt);
            }
            if (active.secondsLeft <= 0f) {
                active.bonus.expire(hero);
                it.remove();
            }
        }
    }

    /** @return los bonus sueltos en el mapa, en orden de aparición. */
    public List<Bonus> bonuses() {
        return Collections.unmodifiableList(bonuses);
    }

    /**
     * Tipo del bonus de duración activo de un héroe (F3 fase 4): lo lee el
     * servidor para el {@code Snapshot} ({@code boosterTicks} /
     * {@code superchargeTicks}).
     *
     * @param heroId id del héroe
     * @return código de tipo ({@code 0..3}) o -1 si no lleva bonus activo
     */
    public int activeBonusType(int heroId) {
        ActiveBonus active = activeBonuses.get(heroId);
        return active == null ? -1 : active.bonus.typeCode();
    }

    /**
     * Segundos restantes del bonus de duración activo de un héroe (F3 fase
     * 4): lo lee el servidor para los ticks del {@code Snapshot}.
     *
     * @param heroId id del héroe
     * @return segundos restantes (&ge; 0), o 0 si no lleva bonus activo
     */
    public float activeBonusSecondsLeft(int heroId) {
        ActiveBonus active = activeBonuses.get(heroId);
        return active == null ? 0f : Math.max(0f, active.secondsLeft);
    }

    /**
     * Bonus de duración activo de un héroe con su reloj de caducidad (F3
     * fase 4). El reloj lo decrementa {@link World#updateActiveBonuses}; el
     * bonus y el héroe son objetos vivos de la simulación, propiedad del
     * {@code World}.
     */
    private static final class ActiveBonus {

        final Bonus bonus;
        float secondsLeft;

        ActiveBonus(Bonus bonus, float secondsLeft) {
            this.bonus = bonus;
            this.secondsLeft = secondsLeft;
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
     * ¿Hay línea de vista libre entre dos puntos? (fase 3, 05 §3: el cono
     * de visión del guardia exige línea de vista). Usa la retícula
     * <b>viva</b>: un bloque ya roto o un muro artificial cuentan tal como
     * están ahora.
     *
     * @param from punto de origen (centro de una entidad)
     * @param to   punto de destino
     * @return true si no hay ningún tile no pisable entre medias (los
     *         extremos se excluyen: la casilla de cada entidad es suya)
     */
    public boolean hasLineOfSight(Vec2 from, Vec2 to) {
        return wallsBetween(from, to) == 0;
    }

    /**
     * Cuenta los tiles no pisables sobre la línea Bresenham de {@code from}
     * a {@code to}, excluyendo las casillas de los extremos (el brillo del
     * botín delata al héroe si hay ≤ 2 muros entre medias, 05 §3).
     *
     * @param from punto de origen (coordenadas de casilla flotantes)
     * @param to   punto de destino
     * @return cantidad de casillas intermedias no pisables
     */
    public int wallsBetween(Vec2 from, Vec2 to) {
        int x0 = (int) Math.floor(from.x());
        int y0 = (int) Math.floor(from.y());
        int x1 = (int) Math.floor(to.x());
        int y1 = (int) Math.floor(to.y());
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int stepX = x0 < x1 ? 1 : -1;
        int stepY = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        int x = x0;
        int y = y0;
        int walls = 0;
        while (x != x1 || y != y1) {
            int err2 = 2 * err;
            if (err2 > -dy) {
                err -= dy;
                x += stepX;
            }
            if (err2 < dx) {
                err += dx;
                y += stepY;
            }
            if (x == x1 && y == y1) {
                break; // el destino se excluye (la casilla del objetivo es suya)
            }
            if (!isWalkable(x, y)) {
                walls++;
            }
        }
        return walls;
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
     * existir, estar libre, no estar ocupada por un guardia vivo (un muro
     * sobre su casilla congela su A*, que exige origen pisable) y no
     * superar el tope de muros activos; además se verifica que el mapa siga
     * conectado —cada Spawn hacia el Núcleo y el Núcleo hacia la Zona de
     * escape de cada jugador (BFS de F1)— y que ninguna ruta de patrulla de
     * los guardias quede cerrada (tarea 3.9: A* sobre la retícula viva, la
     * misma herramienta del guardia). Si algo falla, la celda queda como
     * estaba y se devuelve {@code false}.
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
        if (guardOccupies(col, row)) {
            return false; // el guardia quedaría congelado dentro del muro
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
        boolean routesOpen = connected && patrolRoutesOpen();
        if (!routesOpen) {
            grid[row][col] = previous;
            return false;
        }
        return true;
    }

    /**
     * @return true si un guardia vivo ocupa la casilla (col, row): colocaría
     *         el muro encima del guardia y su A* (que exige un origen
     *         pisable) lo congelaría para siempre
     */
    private boolean guardOccupies(int col, int row) {
        for (Guard guard : guards) {
            if (guard.isAlive()
                    && (int) Math.floor(guard.position().x()) == col
                    && (int) Math.floor(guard.position().y()) == row) {
                return true;
            }
        }
        return false;
    }

    /**
     * Tarea 3.9 (fase 3): ¿siguen abiertas las rutas de patrulla de todos
     * los guardias vivos tras colocar el muro? Cada pareja consecutiva del
     * ciclo —punto de patrulla → wp0 → wp1 → wp2 → wp3 → punto de
     * patrulla— debe seguir conectada por casillas pisables en la retícula
     * <b>viva</b> (el muro ya está colocado: el A* lo ve). Los guardias
     * abatidos no tienen ruta que proteger.
     *
     * @return true si ninguna ruta quedó cerrada (o no hay guardias)
     */
    private boolean patrolRoutesOpen() {
        if (guards.isEmpty()) {
            return true;
        }
        PathFinder finder = new PathFinder(map);
        for (Guard guard : guards) {
            if (!guard.isAlive()) {
                continue;
            }
            List<Vec2> cycle = new ArrayList<>();
            cycle.add(guard.spawnCell());
            for (int i = 0; i < guard.route().size(); i++) {
                cycle.add(guard.route().waypointAt(i));
            }
            cycle.add(guard.spawnCell()); // el ciclo se cierra en el origen
            for (int i = 0; i + 1 < cycle.size(); i++) {
                Vec2 a = cycle.get(i);
                Vec2 b = cycle.get(i + 1);
                if (!finder.isConnected(this,
                        (int) Math.floor(a.x()), (int) Math.floor(a.y()),
                        (int) Math.floor(b.x()), (int) Math.floor(b.y()))) {
                    return false;
                }
            }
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
     * y la entidad puede deslizar por el otro eje. La hitbox es la del
     * héroe ({@value GameConfig#HERO_SIZE}).
     *
     * @param from posición actual (centro de la entidad)
     * @param delta desplazamiento pedido en este tick (en casillas)
     * @return la posición final efectiva
     */
    public Vec2 resolveMovement(Vec2 from, Vec2 delta) {
        return resolveMovement(from, delta, GameConfig.HERO_SIZE);
    }

    /**
     * Igual que {@link #resolveMovement(Vec2, Vec2)} pero con hitbox de
     * {@code size} casillas: la usa el guardia
     * ({@value GameConfig#GUARD_SIZE}, algo menor que la casilla para no
     * quedarse pegado a los muros al seguir su ruta, fix de 05 §6).
     *
     * @param from  posición actual (centro de la entidad)
     * @param delta desplazamiento pedido en este tick (en casillas)
     * @param size  lado de la hitbox (en casillas)
     * @return la posición final efectiva
     */
    public Vec2 resolveMovement(Vec2 from, Vec2 delta, float size) {
        float x = from.x();
        float y = from.y();
        if (delta.x() != 0f) {
            Rect probe = rectCentrado(x + delta.x(), y, size);
            if (!collides(probe)) {
                x += delta.x();
            } else {
                ProbeRange range = probeRange(probe);
                // La cara del muro bloqueante: el borde de la entidad se pega a ella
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
