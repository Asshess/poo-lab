package ve.ucab.crystalheist.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.combat.Trap;
import ve.ucab.crystalheist.event.AbilityUsed;
import ve.ucab.crystalheist.event.BarrelExploded;
import ve.ucab.crystalheist.event.BlockDestroyed;
import ve.ucab.crystalheist.event.BonusPicked;
import ve.ucab.crystalheist.event.BonusSpawned;
import ve.ucab.crystalheist.event.CrystalDeposited;
import ve.ucab.crystalheist.event.CrystalDropped;
import ve.ucab.crystalheist.event.CrystalPicked;
import ve.ucab.crystalheist.event.CrystalSpawned;
import ve.ucab.crystalheist.event.CountdownCancelled;
import ve.ucab.crystalheist.event.CountdownStarted;
import ve.ucab.crystalheist.event.DashUsed;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.GuardAlerted;
import ve.ucab.crystalheist.event.GuardLostTarget;
import ve.ucab.crystalheist.event.HeroDamaged;
import ve.ucab.crystalheist.event.HeroDied;
import ve.ucab.crystalheist.event.HeroRespawned;
import ve.ucab.crystalheist.event.LeaderCleared;
import ve.ucab.crystalheist.event.LeaderMarked;
import ve.ucab.crystalheist.event.NoiseEmitted;
import ve.ucab.crystalheist.event.SuddenDeathStarted;
import ve.ucab.crystalheist.event.SurgeFired;
import ve.ucab.crystalheist.event.SurgeWarning;
import ve.ucab.crystalheist.event.TrapExploded;
import ve.ucab.crystalheist.event.TrapPlaced;
import ve.ucab.crystalheist.event.WallPlaced;
import ve.ucab.crystalheist.event.WallRejected;
import ve.ucab.crystalheist.guard.Camera;
import ve.ucab.crystalheist.guard.Guard;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.item.Bonus;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Direction;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.net.GameEventMsg;
import ve.ucab.crystalheist.net.HeroState;
import ve.ucab.crystalheist.net.MapStyle;
import ve.ucab.crystalheist.net.MatchEnd;
import ve.ucab.crystalheist.net.MatchStart;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.MoveIntent;
import ve.ucab.crystalheist.net.Snapshot;
import ve.ucab.crystalheist.rules.AwardsComputer;
import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.GameConfig;
import ve.ucab.crystalheist.rules.Mutator;

/**
 * La partida en curso de una sala (doc 04 §3): el {@link World} y la
 * aplicación de las intenciones de los jugadores, más el seguimiento de los
 * héroes dormidos (decisión 8: 30 s tras la desconexión).
 *
 * <p>Solo el hilo de la sala toca esta clase (regla 2 de
 * {@code docs/PROMPT-F2.md}). No es un hilo: el game loop lo avanza la
 * sala con el reloj inyectado ({@link GameLoop}).</p>
 *
 * <p>Desde la fase 4 el mapa lo genera la sala con
 * {@code RuleBasedMapGenerator} a partir de la semilla y el estilo elegidos
 * en el lobby; esta clase solo los transporta en el {@link MatchStart} ya
 * junto con la cuadrícula resultante.</p>
 */
public final class MatchSession {

    private final World world;
    private final long seed;
    private final MapStyle style;
    /** Interruptores M1-M9 y mutador elegidos en el lobby (V6, doc 16 §2). */
    private final Features features;
    private final Mutator mutator;
    private final List<MatchPlayer> players;
    private final Consumer<Message> broadcaster;
    private final int dormantTicks;
    private final Map<Integer, Long> dormantSinceTick = new TreeMap<>();
    /**
     * {@code true} desde que la partida terminó (victoria de Extracción o
     * todos los héroes retirados): {@link #tick()} se convierte en un no-op
     * y {@link #matchEnded()} devuelve {@code true} para que la sala cierre
     * el encuentro (F3 fase 5, RF-21). El {@code MatchEnd} con las stats se
     * difunde una sola vez, en {@link #finishMatch(int)}.
     */
    private boolean matchOver;
    /**
     * Stats de los héroes retirados por dormidos (F3 fase 5): {@link
     * #buildMatchEnd} las usa cuando el héroe ya no está en el mundo, para
     * que la pantalla final refleje lo que el jugador hizo antes de irse en
     * vez de ceros. Desde el contrato V6 (F4 fase 5, S10) incluye las stats
     * ampliadas; desde F4 M8 (fase 8) también las cuatro estadísticas de
     * premios (peso máximo, camuflaje, guardias atraídos y daño de
     * trampas), para que un retirado también compita en {@link
     * #buildAwards()}.
     */
    private final Map<Integer, RetiredStats> retiredStats = new TreeMap<>();

    /**
     * Instantánea de stats de un héroe retirado (F3 fase 5 + F4 M8): los
     * cinco campos del {@code MatchEnd.PlayerResult} más los cuatro de los
     * premios ({@link AwardsComputer.Stats}).
     */
    private record RetiredStats(int kills, int deposited, int deaths,
            int blocksBroken, int damageDealt, int maxWeightUnits,
            float camouflageSeconds, int guardsAttracted, int trapDamage) {
    }

    /**
     * @param world mundo de la partida (ya creado por la sala)
     * @param seed semilla que viaja en el {@code MatchStart}
     * @param style estilo elegido en el lobby (la fase 4 lo usa en el generador)
     * @param features interruptores M1-M9 de la partida (V6; viajan en el
     *                 {@code MatchStart})
     * @param mutator mutador elegido en el lobby (V6; viaja en el {@code
     *                 MatchStart})
     * @param players jugadores de la partida (id, nombre, clase, slot)
     * @param broadcaster envía un mensaje a los jugadores vivos de la sala
     * @param dormantTicks ticks de héroes dormidos antes de retirarlos
     */
    public MatchSession(World world, long seed, MapStyle style, Features features,
            Mutator mutator, List<MatchPlayer> players,
            Consumer<Message> broadcaster, int dormantTicks) {
        this.world = world;
        this.seed = seed;
        this.style = style;
        this.features = features;
        this.mutator = mutator;
        this.players = List.copyOf(players);
        this.broadcaster = broadcaster;
        this.dormantTicks = dormantTicks;
    }

    /** @return el mundo (para snapshots y estado; solo lo toca el hilo de la sala). */
    public World world() {
        return world;
    }

    /** @return los jugadores de la partida. */
    public List<MatchPlayer> players() {
        return players;
    }

    /** @return la semilla de la partida. */
    public long seed() {
        return seed;
    }

    /** @return el estilo elegido en el lobby. */
    public MapStyle style() {
        return style;
    }

    /**
     * Avanza la partida un tick: simula el mundo, convierte los eventos en
     * mensajes de red y retira a los héroes dormidos que cumplieron el plazo.
     * Al terminar la partida (victoria de Extracción —RF-21/22— o todos los
     * héroes retirados) difunde el {@code MatchEnd} con las stats y queda
     * inerte.
     */
    public void tick() {
        if (matchOver) {
            return;
        }
        world.tick(1f / GameConfig.TICK_RATE);
        for (GameEvent event : world.drainEvents()) {
            broadcaster.accept(toMessage(event));
        }
        expireDormantHeroes();
        // Fase 5 (RF-21): la victoria la evalúa el servidor (ExtractionVictory
        // dentro del World). Si terminó, o se fueron todos los héroes, el
        // encuentro cierra con MatchEnd (ganador o NONE) + stats por jugador.
        if (world.victory().isFinished()) {
            finishMatch(world.victory().winnerId());
        } else if (world.heroes().isEmpty()) {
            finishMatch(MatchEnd.NO_WINNER);
        }
    }

    /**
     * Cierra el encuentro: marca la sesión como terminada y difunde el
     * {@code MatchEnd} (una sola vez) con el ganador y las stats por jugador.
     *
     * @param winnerId id del ganador, o {@link MatchEnd#NO_WINNER} (-1)
     */
    private void finishMatch(int winnerId) {
        if (matchOver) {
            return;
        }
        matchOver = true;
        // F4 M8 (doc 16 §M8): los premios se calculan y difunden ANTES del
        // MatchEnd (mismo broadcaster, orden TCP): así el cliente ya tiene
        // los títulos cuando pinta la pantalla de fin. Gateado por el
        // interruptor awards: con él apagado el cierre es el exacto del PDF.
        if (features.awards()) {
            broadcaster.accept(GameEventMsg.awardsComputed(buildAwards()));
        }
        broadcaster.accept(buildMatchEnd(winnerId));
    }

    /**
     * Calcula los premios de cierre (F4 M8, doc 16 §M8): lee las estadísticas
     * M8 de cada jugador —del {@link World} si su héroe sigue en la partida o
     * de la instantánea de retirado si ya se fue— y las pasa a {@link
     * AwardsComputer} (puro y determinista). Convierte el resultado al
     * {@code Award} de red (código de título del doc 16 §M8).
     *
     * @return un premio por jugador como máximo, en orden de jugadores
     */
    private List<GameEventMsg.Award> buildAwards() {
        List<AwardsComputer.Stats> stats = new ArrayList<>(players.size());
        for (MatchPlayer player : players) {
            stats.add(statsOf(player.playerId()));
        }
        List<AwardsComputer.Award> awards = AwardsComputer.compute(stats);
        List<GameEventMsg.Award> out = new ArrayList<>(awards.size());
        for (AwardsComputer.Award award : awards) {
            out.add(new GameEventMsg.Award(award.heroId(), award.title().code()));
        }
        return out;
    }

    /**
     * Estadísticas M8 de un jugador para los premios: las del héroe vivo o
     * las archivadas si se retiró dormido; ceros si nunca registró en el
     * mundo (entró y se fue antes del primer tick).
     *
     * @param playerId id del jugador
     * @return sus {@link AwardsComputer.Stats}
     */
    private AwardsComputer.Stats statsOf(int playerId) {
        for (Hero hero : world.heroes()) {
            if (hero.id() == playerId) {
                return new AwardsComputer.Stats(hero.id(), hero.maxWeightUnits(),
                        hero.camouflageSeconds(), hero.guardsAttractedCount(),
                        hero.blocksBrokenCount(), hero.trapDamageCount(),
                        hero.deathCount());
            }
        }
        RetiredStats archived = retiredStats.get(playerId);
        if (archived == null) {
            return new AwardsComputer.Stats(playerId, 0, 0f, 0, 0, 0, 0);
        }
        return new AwardsComputer.Stats(playerId, archived.maxWeightUnits(),
                archived.camouflageSeconds(), archived.guardsAttracted(),
                archived.blocksBroken(), archived.trapDamage(), archived.deaths());
    }

    /**
     * Construye el {@code MatchEnd} con las stats por jugador (RF-21): bajas
     * ({@code killCount}, acreditadas por el World al morir un rival) y
     * cristales depositados ({@code depositedCount}); desde el contrato V6
     * (F4 fase 5, S10) también las muertes, los bloques rotos y el daño
     * infligido. Un héroe retirado por dormido usa la instantánea de {@link
     * #retiredStats} (lo que hizo antes de irse); uno nunca registrado en el
     * mundo contribuye con ceros.
     *
     * @param winnerId id del ganador, o {@link MatchEnd#NO_WINNER}
     */
    private MatchEnd buildMatchEnd(int winnerId) {
        List<MatchEnd.PlayerResult> results = new ArrayList<>(players.size());
        for (MatchPlayer player : players) {
            int kills = 0;
            int crystals = 0;
            int deaths = 0;
            int blocks = 0;
            int damage = 0;
            boolean encontrado = false;
            for (Hero hero : world.heroes()) {
                if (hero.id() == player.playerId()) {
                    kills = hero.killCount();
                    crystals = hero.depositedCount();
                    deaths = hero.deathCount();
                    blocks = hero.blocksBrokenCount();
                    damage = hero.damageDealtCount();
                    encontrado = true;
                    break;
                }
            }
            if (!encontrado) {
                RetiredStats archivadas = retiredStats.get(player.playerId());
                if (archivadas != null) {
                    kills = archivadas.kills();
                    crystals = archivadas.deposited();
                    deaths = archivadas.deaths();
                    blocks = archivadas.blocksBroken();
                    damage = archivadas.damageDealt();
                }
            }
            results.add(new MatchEnd.PlayerResult(player.playerId(), kills, crystals,
                    deaths, blocks, damage));
        }
        return new MatchEnd(winnerId, results);
    }

    /**
     * Marca a un jugador como desconectado: su héroe queda dormido (congelado
     * en el snapshot) y se retira al cumplir los ticks de plazo (doc 04 §7).
     */
    public void markDormant(int playerId) {
        MatchPlayer player = byId(playerId);
        world.setMoveIntent(player.playerId(), Vec2.ZERO);
        dormantSinceTick.put(playerId, world.tickCount());
    }

    /**
     * @return {@code true} si la partida terminó: por victoria de
     *         Extracción o retiro de todos los héroes (F3 fase 5, RF-21).
     *         Lo consulta la sala ({@code Room.runOnce}) para cerrar el
     *         encuentro; el {@code MatchEnd} ya se difundió en
     *         {@link #finishMatch(int)} durante el último {@link #tick()}.
     */
    public boolean matchEnded() {
        return matchOver || world.heroes().isEmpty();
    }

    /** Aplica una intención de movimiento (bitmask de {@link MoveIntent} → vector). */
    public void applyMove(int playerId, int mask) {
        world.setMoveIntent(playerId, maskToVec2(mask));
    }

    /** Aplica un disparo primario en la dirección de la mira. */
    public void applyShoot(int playerId, Direction direction) {
        world.shoot(playerId, new Vec2(direction.dx(), direction.dy()));
    }

    /** Aplica la habilidad especial (la dirección del mensaje se ignora:
     *  el mundo la resuelve por la mirada del héroe, F1). */
    public void applyAbility(int playerId) {
        world.activateAbility(playerId);
    }

    /**
     * Aplica la intención de esquiva (F4 M9, doc 16 §M9; V8): el {@link
     * World} valida el interruptor {@code dash}, la clase (el Tanque no la
     * tiene), el peso y el cooldown — la sesión solo reenvía (regla 1 de
     * {@code AGENTS.md}).
     */
    public void applyDash(int playerId) {
        world.dash(playerId);
    }

    /** Emite el snapshot actual a todos los jugadores vivos de la sala (20 Hz). */
    public void broadcastSnapshot() {
        broadcaster.accept(buildSnapshot());
    }

    /**
     * Convierte el estado actual del mundo en un {@link Snapshot} (estado
     * absoluto, 20 Hz; doc 04 §5).
     */
    public Message buildSnapshot() {
        List<Snapshot.SnapshotHero> heroes = new ArrayList<>(world.heroes().size());
        for (Hero hero : world.heroes()) {
            Vec2 pos = hero.position();
            // El reloj de los efectos de bonus lo lleva el World (F3 fase 4):
            // un efecto a la vez por héroe, así que basta su tipo para saber
            // si los ticks son de propulsor o de supercargador.
            int activeBonus = world.activeBonusType(hero.id());
            float activeSeconds = world.activeBonusSecondsLeft(hero.id());
            heroes.add(new Snapshot.SnapshotHero(hero.id(),
                    (short) Math.round(pos.x() * 10),
                    (short) Math.round(pos.y() * 10),
                    (short) hero.hp(),
                    hero.isAlive(),
                    heroState(hero),
                    hero.heroClass(),
                    // V7 (F4 M5): carried son UNIDADES DE PESO (el cristal
                    // mayor cuenta 3), no el número de cristales — así el
                    // halo del cliente «brilla como tres» sin lógica extra.
                    // Con bigCrystal apagado coincide con crystalCount().
                    hero.weightUnits(),
                    hero.depositedCount(),
                    respawnTicks(hero),
                    hero.isCamouflaged(),
                    activeBonus == Bonus.CODE_BOOSTER
                            ? secondsToTicks(activeSeconds) : (short) 0,
                    activeBonus == Bonus.CODE_SUPERCHARGER
                            ? secondsToTicks(activeSeconds) : (short) 0));
        }
        List<Snapshot.SnapshotProjectile> projectiles = new ArrayList<>();
        world.projectiles().forEach(p -> {
            Vec2 pos = p.position();
            projectiles.add(new Snapshot.SnapshotProjectile(p.id(),
                    (short) Math.round(pos.x() * 10),
                    (short) Math.round(pos.y() * 10),
                    velocityToDirection(p.velocity())));
        });
        List<Snapshot.SnapshotCrystal> crystals = new ArrayList<>(world.crystals().size());
        for (Crystal crystal : world.crystals()) {
            Vec2 pos = crystal.position();
            // V7 (F4 M5): el cristal mayor de la sobrecarga viaja con su kind
            // (3) para que el cliente lo pinte grande.
            crystals.add(new Snapshot.SnapshotCrystal(crystal.id(),
                    (short) Math.round(pos.x() * 10),
                    (short) Math.round(pos.y() * 10),
                    crystal.carrierId(),
                    crystal.kind()));
        }
        // Fase 3: guardias (los muertos viajan con hp=0 hasta reaparecer,
        // 05 §5) y trampas activas del Saboteador.
        List<Snapshot.SnapshotGuard> guards = new ArrayList<>(world.guards().size());
        for (Guard guard : world.guards()) {
            Vec2 pos = guard.position();
            Vec2 facing = guard.facing();
            guards.add(new Snapshot.SnapshotGuard(guard.id(),
                    (short) Math.round(pos.x() * 10),
                    (short) Math.round(pos.y() * 10),
                    (short) guard.hp(),
                    guard.stateType(),
                    (short) Math.round(facing.x() * 10),
                    (short) Math.round(facing.y() * 10),
                    // V9 (F4 M7): la variante (0 = común, 1 = sabueso) para
                    // que el cliente pinte el tipo y omita el cono del sabueso.
                    guard.kindCode()));
        }
        List<Snapshot.SnapshotTrap> traps = new ArrayList<>(world.traps().size());
        for (Trap trap : world.traps()) {
            traps.add(new Snapshot.SnapshotTrap(trap.id(),
                    (short) trap.col(), (short) trap.row()));
        }
        // Fase 4: bonus sueltos en el mapa (RF-18). No se interpolan en el
        // cliente: están quietos donde cayó el bloque.
        List<Snapshot.SnapshotBonus> bonuses = new ArrayList<>(world.bonuses().size());
        for (Bonus bonus : world.bonuses()) {
            Vec2 pos = bonus.position();
            bonuses.add(new Snapshot.SnapshotBonus(bonus.id(),
                    (short) Math.round(pos.x() * 10),
                    (short) Math.round(pos.y() * 10),
                    bonus.typeCode()));
        }
        // V9 (F4 M7, doc 16 §M7): cámaras de seguridad con el ángulo actual
        // de su cono (décimas de grado). No se interpolan en el cliente:
        // están fijas en su muro y el giro es lento (60°/s).
        List<Snapshot.SnapshotCamera> cameras = new ArrayList<>(world.cameras().size());
        for (Camera camera : world.cameras()) {
            Vec2 pos = camera.position();
            cameras.add(new Snapshot.SnapshotCamera(camera.id(),
                    (short) Math.round(pos.x() * 10),
                    (short) Math.round(pos.y() * 10),
                    (short) Math.round(camera.angleDegrees() * 10)));
        }
        return new Snapshot(world.tickCount(), heroes, projectiles, crystals,
                guards, traps, bonuses, cameras);
    }

    /**
     * Segundos de un efecto de bonus a ticks del servidor (mismo criterio que
     * {@link #respawnTicks}): el cliente los convierte a segundos dividiendo
     * por {@link GameConfig#TICK_RATE}.
     */
    static short secondsToTicks(float seconds) {
        return (short) Math.ceil(seconds * GameConfig.TICK_RATE);
    }

    /**
     * Construye el {@link MatchStart} con la cuadrícula completa del mapa
     * (plan 14 §7: el servidor manda el mapa, el cliente no lo genera).
     *
     * @param hostId id del anfitrión
     */
    public Message buildMatchStart(int hostId) {
        WorldMap map = world.map();
        int width = map.width();
        int height = map.height();
        byte[] grid = new byte[width * height];
        for (int row = 0; row < height; row++) {
            for (int col = 0; col < width; col++) {
                grid[row * width + col] = world.tileAt(col, row).code();
            }
        }
        List<MatchStart.Cell> spawns = new ArrayList<>();
        List<List<MatchStart.Cell>> zonas = new ArrayList<>();
        for (int player = 1; player <= 3; player++) {
            Vec2 spawn = map.spawn(player);
            if (spawn == null) {
                continue;
            }
            spawns.add(new MatchStart.Cell(
                    Math.toIntExact(Math.round(spawn.x())), Math.toIntExact(Math.round(spawn.y()))));
            List<MatchStart.Cell> zona = new ArrayList<>();
            for (Vec2 cell : map.zoneCells(player)) {
                zona.add(new MatchStart.Cell(
                        Math.toIntExact(Math.round(cell.x())),
                        Math.toIntExact(Math.round(cell.y()))));
            }
            zonas.add(zona);
        }
        return new MatchStart(seed, style, width, height, grid,
                new MatchStart.Cell(Math.toIntExact(Math.round(map.core().x())),
                        Math.toIntExact(Math.round(map.core().y()))),
                spawns, zonas, hostId, features, mutator);
    }

    /** Estado de red de un héroe: dormido si su jugador se fue, muerto si quedó sin HP. */
    public HeroState heroState(Hero hero) {
        if (dormantSinceTick.containsKey(hero.id())) {
            return HeroState.DORMANT;
        }
        return hero.isAlive() ? HeroState.ACTIVE : HeroState.DEAD;
    }

    /** Convierte un evento del mundo en mensaje de protocolo (doc 02 §6). */
    static GameEventMsg toMessage(GameEvent event) {
        if (event instanceof HeroDamaged damaged) {
            return GameEventMsg.heroDamaged(damaged.heroId(), damaged.damage());
        }
        if (event instanceof AbilityUsed used) {
            return GameEventMsg.abilityUsed(used.heroId(), used.type());
        }
        if (event instanceof BlockDestroyed broken) {
            return GameEventMsg.blockDestroyed(broken.col(), broken.row());
        }
        if (event instanceof WallRejected rejected) {
            return GameEventMsg.wallRejected(rejected.heroId(), rejected.col(), rejected.row());
        }
        if (event instanceof WallPlaced placed) {
            return GameEventMsg.wallPlaced(placed.heroId(), placed.col(), placed.row());
        }
        if (event instanceof CrystalSpawned) {
            // Sin payload: la posición del cristal viaja en el Snapshot.
            return GameEventMsg.crystalSpawned();
        }
        if (event instanceof CrystalPicked picked) {
            return GameEventMsg.crystalPicked(picked.heroId());
        }
        if (event instanceof HeroDied died) {
            return GameEventMsg.heroDied(died.heroId());
        }
        if (event instanceof HeroRespawned respawned) {
            return GameEventMsg.heroRespawned(respawned.heroId());
        }
        if (event instanceof CrystalDropped dropped) {
            return GameEventMsg.crystalDropped(dropped.heroId());
        }
        if (event instanceof CrystalDeposited deposited) {
            return GameEventMsg.crystalDeposited(deposited.heroId());
        }
        if (event instanceof GuardAlerted alerted) {
            return GameEventMsg.guardAlerted(alerted.guardId(), alerted.heroId());
        }
        if (event instanceof GuardLostTarget lost) {
            return GameEventMsg.guardLostTarget(lost.guardId());
        }
        if (event instanceof TrapPlaced placed) {
            return GameEventMsg.trapPlaced(placed.heroId(), placed.col(), placed.row());
        }
        if (event instanceof TrapExploded exploded) {
            return GameEventMsg.trapExploded(exploded.col(), exploded.row());
        }
        if (event instanceof BonusSpawned spawned) {
            // La posición del bonus viaja en el Snapshot (bonuses[]), mismo
            // criterio que CrystalSpawned; el tipo (V6) elige el efecto de
            // aparición en el cliente.
            return GameEventMsg.bonusSpawned(spawned.bonusType());
        }
        if (event instanceof BonusPicked picked) {
            // V6: el tipo viaja en el evento para la variante de SFX.
            return GameEventMsg.bonusPicked(picked.heroId(), picked.bonusType());
        }
        if (event instanceof CountdownStarted started) {
            return GameEventMsg.countdownStarted(started.leaderId());
        }
        if (event instanceof CountdownCancelled cancelled) {
            return GameEventMsg.countdownCancelled(cancelled.stealerId());
        }
        if (event instanceof SuddenDeathStarted) {
            // Sin payload: la muerte súbita es un estado global de la
            // partida (F3 fase 6); la duración la conoce GameConfig.
            return GameEventMsg.suddenDeath();
        }
        // F4 M1 (doc 16 §M1): el ruido viaja con su radio (ya escalado por
        // el mutador) y su fuente para las ondas del cliente y el SFX.
        if (event instanceof NoiseEmitted noise) {
            return GameEventMsg.noiseEmitted(noise.heroId(), noise.col(),
                    noise.row(), noise.radius(), noise.source());
        }
        // F4 M2 (doc 16 §M2): aviso y disparo de la sobrecarga del Núcleo.
        if (event instanceof SurgeWarning warning) {
            return GameEventMsg.surgeWarning(warning.seconds());
        }
        if (event instanceof SurgeFired) {
            return GameEventMsg.surgeFired();
        }
        // F4 M4 (doc 16 §M4): marca de líder (el cliente dibuja la flecha
        // pulsante y el ícono «Marcado»; la decisión es del servidor).
        if (event instanceof LeaderMarked marked) {
            return GameEventMsg.leaderMarked(marked.heroId());
        }
        if (event instanceof LeaderCleared) {
            return GameEventMsg.leaderCleared();
        }
        // F4 M9 (doc 16 §M9): esquiva — el cliente suena el SFX y pinta el
        // polvo; la posición del salto la manda el snapshot.
        if (event instanceof DashUsed used) {
            return GameEventMsg.dashUsed(used.heroId());
        }
        // F4 M6 (doc 16 §M6): detonó un barril — el cliente suena la
        // explosión y pinta el fogonazo en la casilla.
        if (event instanceof BarrelExploded exploded) {
            return GameEventMsg.barrelExploded(exploded.col(), exploded.row());
        }
        throw new IllegalArgumentException("evento sin mensaje de protocolo: " + event);
    }

    /**
     * Ticks de respawn restantes de un héroe muerto (RF-17, fase 2): 0 si
     * no está esperando renacer. El cliente lo convierte a segundos
     * dividiendo por {@link GameConfig#TICK_RATE}.
     */
    static int respawnTicks(Hero hero) {
        return hero.isDead()
                ? (int) Math.ceil(hero.respawnSecondsLeft() * GameConfig.TICK_RATE)
                : 0;
    }

    /**
     * Bitmask de {@link MoveIntent} → vector de intención no normalizado
     * (N/E/S/O; el {@code World} normaliza para que la diagonal no gane).
     */
    static Vec2 maskToVec2(int mask) {
        float x = (hasBit(mask, MoveIntent.EAST_BIT) ? 1 : 0)
                - (hasBit(mask, MoveIntent.WEST_BIT) ? 1 : 0);
        float y = (hasBit(mask, MoveIntent.SOUTH_BIT) ? 1 : 0)
                - (hasBit(mask, MoveIntent.NORTH_BIT) ? 1 : 0);
        return new Vec2(x, y);
    }

    private static boolean hasBit(int mask, int bit) {
        return (mask & bit) != 0;
    }

    /** Velocidad de un proyectil → dirección de red (la más cercana de las 8). */
    static Direction velocityToDirection(Vec2 velocity) {
        int dx = (int) Math.round(velocity.x());
        int dy = (int) Math.round(velocity.y());
        for (Direction direction : Direction.values()) {
            if (direction.dx() == dx && direction.dy() == dy) {
                return direction;
            }
        }
        return Direction.EAST; // la velocidad nunca es cero
    }

    private void expireDormantHeroes() {
        for (Map.Entry<Integer, Long> entry : new TreeMap<>(dormantSinceTick).entrySet()) {
            if (world.tickCount() - entry.getValue() >= dormantTicks) {
                snapshotRetiredStats(entry.getKey());
                world.removeHero(entry.getKey());
                dormantSinceTick.remove(entry.getKey());
            }
        }
    }

    /**
     * Guarda las stats del héroe que va a retirarse (F3 fase 5): los
     * {@code MatchEnd} necesitan las bajas y los depositados de cada
     * jugador aunque su héroe ya no esté en el mundo. Sin este
     * instantánea, un jugador que se fue a mitad de partida aparecería con
     * 0/0 en la pantalla final aunque hubiera ganado antes.
     *
     * @param heroId id del héroe que se retira
     */
    private void snapshotRetiredStats(int heroId) {
        for (Hero hero : world.heroes()) {
            if (hero.id() == heroId) {
                retiredStats.put(heroId, new RetiredStats(
                        hero.killCount(), hero.depositedCount(), hero.deathCount(),
                        hero.blocksBrokenCount(), hero.damageDealtCount(),
                        hero.maxWeightUnits(), hero.camouflageSeconds(),
                        hero.guardsAttractedCount(), hero.trapDamageCount()));
                return;
            }
        }
    }

    private MatchPlayer byId(int playerId) {
        for (MatchPlayer player : players) {
            if (player.playerId() == playerId) {
                return player;
            }
        }
        throw new IllegalArgumentException("el jugador " + playerId + " no está en la partida");
    }

    /**
     * Jugador de la partida.
     *
     * @param playerId id asignado por el servidor
     * @param name nombre visible
     * @param heroClass clase elegida en el lobby (por defecto Tirador)
     * @param slot slot de la sala (0–2, por orden de llegada)
     */
    public record MatchPlayer(int playerId, String name, HeroClass heroClass, int slot) {
    }
}
