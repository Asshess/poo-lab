package ve.ucab.crystalheist.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.combat.Trap;
import ve.ucab.crystalheist.event.AbilityUsed;
import ve.ucab.crystalheist.event.BlockDestroyed;
import ve.ucab.crystalheist.event.BonusPicked;
import ve.ucab.crystalheist.event.BonusSpawned;
import ve.ucab.crystalheist.event.CrystalDeposited;
import ve.ucab.crystalheist.event.CrystalDropped;
import ve.ucab.crystalheist.event.CrystalPicked;
import ve.ucab.crystalheist.event.CrystalSpawned;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.GuardAlerted;
import ve.ucab.crystalheist.event.GuardLostTarget;
import ve.ucab.crystalheist.event.HeroDamaged;
import ve.ucab.crystalheist.event.HeroDied;
import ve.ucab.crystalheist.event.HeroRespawned;
import ve.ucab.crystalheist.event.TrapExploded;
import ve.ucab.crystalheist.event.TrapPlaced;
import ve.ucab.crystalheist.event.WallPlaced;
import ve.ucab.crystalheist.event.WallRejected;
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
import ve.ucab.crystalheist.net.MatchStart;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.MoveIntent;
import ve.ucab.crystalheist.net.Snapshot;
import ve.ucab.crystalheist.rules.GameConfig;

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
    private final List<MatchPlayer> players;
    private final Consumer<Message> broadcaster;
    private final int dormantTicks;
    private final Map<Integer, Long> dormantSinceTick = new TreeMap<>();

    /**
     * @param world mundo de la partida (ya creado por la sala)
     * @param seed semilla que viaja en el {@code MatchStart}
     * @param style estilo elegido en el lobby (la fase 4 lo usa en el generador)
     * @param players jugadores de la partida (id, nombre, clase, slot)
     * @param broadcaster envía un mensaje a los jugadores vivos de la sala
     * @param dormantTicks ticks de héroes dormidos antes de retirarlos
     */
    public MatchSession(World world, long seed, MapStyle style, List<MatchPlayer> players,
            Consumer<Message> broadcaster, int dormantTicks) {
        this.world = world;
        this.seed = seed;
        this.style = style;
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
     */
    public void tick() {
        world.tick(1f / GameConfig.TICK_RATE);
        for (GameEvent event : world.drainEvents()) {
            broadcaster.accept(toMessage(event));
        }
        expireDormantHeroes();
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

    /** @return true si ya no queda ningún héroe en la partida. */
    public boolean matchEnded() {
        return world.heroes().isEmpty();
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
                    hero.crystalCount(),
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
            crystals.add(new Snapshot.SnapshotCrystal(crystal.id(),
                    (short) Math.round(pos.x() * 10),
                    (short) Math.round(pos.y() * 10),
                    crystal.carrierId()));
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
                    (short) Math.round(facing.y() * 10)));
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
        return new Snapshot(world.tickCount(), heroes, projectiles, crystals,
                guards, traps, bonuses);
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
                spawns, zonas, hostId);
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
        if (event instanceof BonusSpawned) {
            // Sin payload: posición y tipo del bonus viajan en el Snapshot
            // (bonuses[]), mismo criterio que CrystalSpawned.
            return GameEventMsg.bonusSpawned();
        }
        if (event instanceof BonusPicked picked) {
            return GameEventMsg.bonusPicked(picked.heroId());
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
                world.removeHero(entry.getKey());
                dormantSinceTick.remove(entry.getKey());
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
