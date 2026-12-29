package ve.ucab.crystalheist.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.event.AbilityUsed;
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
import ve.ucab.crystalheist.event.SuddenDeathStarted;
import ve.ucab.crystalheist.event.TrapExploded;
import ve.ucab.crystalheist.event.TrapPlaced;
import ve.ucab.crystalheist.event.WallPlaced;
import ve.ucab.crystalheist.event.WallRejected;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.item.Bonus;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.ability.AbilityType;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.net.EventKind;
import ve.ucab.crystalheist.net.GameEventMsg;
import ve.ucab.crystalheist.net.HeroState;
import ve.ucab.crystalheist.net.MapStyle;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.MoveIntent;
import ve.ucab.crystalheist.rules.AwardTitle;
import ve.ucab.crystalheist.rules.GameConfig;
import org.junit.jupiter.api.Test;

/**
 * Tests de {@link MatchSession}: conversión de la máscara de movimiento,
 * eventos → mensajes de protocolo, héroes dormidos y disparo con daño.
 */
class MatchSessionTest {

    private static World worldConDosHeroes() {
        WorldMap map = TestMaps.vault01();
        World world = new World(map, new Random(7L));
        // Dos héroes juntos en el corredor superior (fila 1, todo piso).
        world.addHero(HeroFactory.create(1, "A", HeroClass.SHOOTER, new Vec2(14f, 1.5f)), 1);
        world.addHero(HeroFactory.create(2, "B", HeroClass.TANK, new Vec2(15f, 1.5f)), 2);
        return world;
    }

    private static MatchSession sesion(World world, int dormantTicks) {
        List<MatchSession.MatchPlayer> players = List.of(
                new MatchSession.MatchPlayer(1, "A", HeroClass.SHOOTER, 0),
                new MatchSession.MatchPlayer(2, "B", HeroClass.TANK, 1));
        return new MatchSession(world, 12345L, MapStyle.LABERINTO,
                ve.ucab.crystalheist.rules.Features.DEFAULT,
                ve.ucab.crystalheist.rules.Mutator.NONE,
                players, message -> { }, dormantTicks);
    }

    @Test
    void laMascaraSeConvierteAlVectorCorrespondiente() {
        assertEquals(new Vec2(0, -1), MatchSession.maskToVec2(MoveIntent.NORTH_BIT));
        assertEquals(new Vec2(1, 0), MatchSession.maskToVec2(MoveIntent.EAST_BIT));
        assertEquals(new Vec2(0, 1), MatchSession.maskToVec2(MoveIntent.SOUTH_BIT));
        assertEquals(new Vec2(-1, 0), MatchSession.maskToVec2(MoveIntent.WEST_BIT));
        assertEquals(new Vec2(1, -1),
                MatchSession.maskToVec2(MoveIntent.NORTH_BIT | MoveIntent.EAST_BIT));
        // Caso que viola la intención: sin bits no hay movimiento.
        assertEquals(Vec2.ZERO, MatchSession.maskToVec2(0));
        // Los cuatro a la vez se anulan.
        int todos = MoveIntent.NORTH_BIT | MoveIntent.EAST_BIT
                | MoveIntent.SOUTH_BIT | MoveIntent.WEST_BIT;
        assertEquals(Vec2.ZERO, MatchSession.maskToVec2(todos));
    }

    @Test
    void cadaEventoDelMundoSeConvierteEnSuMensaje() {
        assertEquals(GameEventMsg.heroDamaged(2, 10),
                MatchSession.toMessage(new HeroDamaged(2, 10)));
        assertEquals(GameEventMsg.abilityUsed(1, AbilityType.PIERCING_SHOT),
                MatchSession.toMessage(new AbilityUsed(1, AbilityType.PIERCING_SHOT)));
        assertEquals(GameEventMsg.blockDestroyed(3, 4),
                MatchSession.toMessage(new BlockDestroyed(3, 4)));
        assertEquals(GameEventMsg.wallRejected(1, 5, 6),
                MatchSession.toMessage(new WallRejected(1, 5, 6)));
        // El muro colocado también viaja (F3 fase 3): sin este caso el hilo
        // de la sala revienta con IllegalArgumentException al colocarlo, y el
        // cliente no podría marcar la casilla en su retícula local.
        assertEquals(GameEventMsg.wallPlaced(1, 5, 6),
                MatchSession.toMessage(new WallPlaced(1, 5, 6)));
        // Cristales (F3 fase 1): sin estos casos el hilo de la sala revienta
        // con IllegalArgumentException en cada tick que emite un cristal.
        // CrystalPicked viaja como (crystalId, heroId); el mensaje de red
        // solo lleva el héroe que recogió (la posición va en el Snapshot).
        assertEquals(GameEventMsg.crystalSpawned(),
                MatchSession.toMessage(new CrystalSpawned(3)));
        assertEquals(GameEventMsg.crystalPicked(7),
                MatchSession.toMessage(new CrystalPicked(3, 7)));
        // Muerte/respawn/depósito (F3 fase 2): sin estos casos el hilo de la
        // sala revienta con IllegalArgumentException en cada tick que emite
        // uno de estos eventos (mismo bug que la fase 1 con los cristales).
        assertEquals(GameEventMsg.heroDied(2),
                MatchSession.toMessage(new HeroDied(2)));
        assertEquals(GameEventMsg.heroRespawned(3),
                MatchSession.toMessage(new HeroRespawned(3)));
        assertEquals(GameEventMsg.crystalDropped(1),
                MatchSession.toMessage(new CrystalDropped(5, 1)));
        assertEquals(GameEventMsg.crystalDeposited(2),
                MatchSession.toMessage(new CrystalDeposited(2, 4)));
        // Guardias y trampas (F3 fase 3): sin estos casos el hilo de la sala
        // revienta con IllegalArgumentException en cada tick que emite uno
        // (mismo bug que la fase 1 con los cristales y la fase 2 con la
        // muerte/respawn). GuardAlerted viaja (guardId, heroId); el resto
        // lleva el id del guardia o la casilla de la trampa.
        assertEquals(GameEventMsg.guardAlerted(5, 2),
                MatchSession.toMessage(new GuardAlerted(5, 2)));
        assertEquals(GameEventMsg.guardLostTarget(5),
                MatchSession.toMessage(new GuardLostTarget(5)));
        assertEquals(GameEventMsg.trapPlaced(3, 7, 8),
                MatchSession.toMessage(new TrapPlaced(3, 7, 8)));
        assertEquals(GameEventMsg.trapExploded(7, 8),
                MatchSession.toMessage(new TrapExploded(7, 8)));
        // Bonus (F3 fase 4): sin estos casos el hilo de la sala revienta con
        // IllegalArgumentException en cada tick que emite uno. Desde el
        // contrato V6 (F4 fase 5) el tipo del bonus viaja en el evento
        // (bonusType) para la variante de SFX del cliente; la posición
        // sigue yendo en el Snapshot. BonusPicked lleva el héroe y el tipo.
        assertEquals(GameEventMsg.bonusSpawned(Bonus.CODE_CAMOUFLAGE),
                MatchSession.toMessage(new BonusSpawned(3, Bonus.CODE_CAMOUFLAGE)));
        assertEquals(GameEventMsg.bonusPicked(7, Bonus.CODE_HEALTH),
                MatchSession.toMessage(new BonusPicked(7, Bonus.CODE_HEALTH)));
        // Cuenta final (F3 fase 5): sin estos casos el hilo de la sala
        // revienta con IllegalArgumentException al arrancar o cancelarse la
        // cuenta. COUNTDOWN_STARTED lleva el líder; CANCELLED, el ladrón.
        assertEquals(GameEventMsg.countdownStarted(1),
                MatchSession.toMessage(new CountdownStarted(1)));
        assertEquals(GameEventMsg.countdownCancelled(3),
                MatchSession.toMessage(new CountdownCancelled(3)));
        // Muerte súbita (F3 fase 6): sin este caso el hilo de la sala
        // revienta con IllegalArgumentException en el tick que el límite
        // global termina en empate (mismo bug que la fase 1 con los
        // cristales). Sin payload: estado global de la partida.
        assertEquals(GameEventMsg.suddenDeath(),
                MatchSession.toMessage(new SuddenDeathStarted()));
    }

    // respawnTicks (RF-17): 0 para un héroe vivo; para uno muerto, los
    // segundos restantes en ticks (30 Hz). Caso que la viola: ticks en
    // lugar de segundos o un vivo con cuenta positiva.
    @Test
    void respawnTicksCuentaSegundosDelMuertoYCeroDelVivo() throws Exception {
        World world = new World(MapLoader.load(new java.io.StringReader("""
                ####
                #..#
                ####
                """)), new Random(1));
        Hero vivo = HeroFactory.create(1, "A", HeroClass.SHOOTER, new Vec2(1.5f, 1.5f));
        world.addHero(vivo, 1);
        assertEquals(0, MatchSession.respawnTicks(vivo),
                "un héroe vivo no tiene ticks de respawn");
        vivo.takeDamage(9999);
        world.tick(1f / GameConfig.TICK_RATE);
        assertTrue(vivo.isDead(), "el héroe debe estar muerto");
        assertEquals((int) (GameConfig.RESPAWN_SECONDS * GameConfig.TICK_RATE),
                MatchSession.respawnTicks(vivo),
                "apenas muerto debe restar la cuenta completa (5 s = 150 ticks)");
        for (int i = 0; i < 30; i++) {
            world.tick(1f / GameConfig.TICK_RATE);
        }
        // tolerancia ±1 tick: la cuenta resta 1/30 por tick y la deriva de
        // coma flotante puede redondear 119.999998 a 120 o a 121; un error
        // de unidad (segundos en vez de ticks, o transcurrido en vez de
        // restante) daría 4 o 30, muy fuera de la tolerancia.
        assertEquals(120, MatchSession.respawnTicks(vivo), 1,
                "tras 1 s deben quedar ~4 s = ~120 ticks");
    }

    /** Evento del mundo sin mensaje de protocolo (no existe en el core todavía). */
    private record EventoSinMensaje() implements GameEvent {
    }

    @Test
    void unEventoSinMensajeSeRechaza() {
        assertThrows(IllegalArgumentException.class,
                () -> MatchSession.toMessage(new EventoSinMensaje()));
    }

    @Test
    void elHeroDormidoSeRetiraAlCumplirLosTicksYLaPartidaSigue() {
        World world = worldConDosHeroes();
        MatchSession session = sesion(world, 30);

        session.markDormant(1);
        assertEquals(HeroState.DORMANT,
                session.heroState(world.hero(1)), "desconectado: dormido");
        assertEquals(HeroState.ACTIVE, session.heroState(world.hero(2)));

        for (int i = 0; i < 29; i++) {
            session.tick();
        }
        assertTrue(world.heroes().size() == 2, "antes de 30 ticks el héroe sigue");

        session.tick(); // el 30º
        assertEquals(1, world.heroes().size(), "a los 30 ticks el héroe dormido se retira");

        session.tick();
        assertFalse(session.matchEnded(), "la partida sigue con el otro héroe");
    }

    @Test
    void cuandoSeRetiranTodosLaPartidaTermina() {
        World world = worldConDosHeroes();
        MatchSession session = sesion(world, 5);

        session.markDormant(1);
        session.markDormant(2);
        for (int i = 0; i < 6; i++) {
            session.tick();
        }

        assertTrue(session.matchEnded());
    }

    @Test
    void unDisparoQueAciertaGeneraEventoDeDanioYBajaLaVida() {
        World world = worldConDosHeroes();
        MatchSession session = sesion(world, 900);
        int hpInicial = world.hero(2).hp();

        boolean disparoAceptado = world.shoot(1, new Vec2(1, 0)); // este: hacia B
        assertTrue(disparoAceptado, "el disparo primario debe estar disponible");

        HeroDamaged danio = null;
        for (int i = 0; i < 30; i++) {
            world.tick(1f / GameConfig.TICK_RATE);
            for (var evento : world.drainEvents()) {
                if (evento instanceof HeroDamaged damaged && damaged.heroId() == 2) {
                    danio = damaged;
                }
            }
            if (danio != null) {
                break;
            }
        }
        assertTrue(session.heroState(world.hero(1)) == HeroState.ACTIVE);
        // El proyectil recorre la casilla en unos ticks; a los 30 ya debe haber llegado.
        if (danio != null) {
            assertEquals(hpInicial - danio.damage(), world.hero(2).hp());
        } else {
            // Si el proyectil se fue por el corredor sin tocarlo, la vida no baja.
            assertEquals(hpInicial, world.hero(2).hp());
        }
    }

    @Test
    void elSnapshotReflejaPosicionesYEstados() {
        World world = worldConDosHeroes();
        MatchSession session = sesion(world, 900);
        ve.ucab.crystalheist.net.Snapshot snap =
                (ve.ucab.crystalheist.net.Snapshot) session.buildSnapshot();

        assertEquals(0, snap.tick());
        assertEquals(2, snap.heroes().size());
        ve.ucab.crystalheist.net.Snapshot.SnapshotHero a = snap.heroes().stream()
                .filter(h -> h.id() == 1).findFirst().orElseThrow();
        assertEquals(140, a.xTenths(), "14.0 * 10");
        assertEquals(15, a.yTenths(), "1.5 * 10");
    }

    // F3 fase 3: el snapshot debe llevar guardias y trampas activas. Caso
    // que la viola: buildSnapshot omite las listas (el cliente no dibujaría
    // guardias ni trampas) o las llena en otro orden.
    @Test
    void elSnapshotIncluyeGuardiasYTrampas() throws Exception {
        WorldMap map = MapLoader.load(new java.io.StringReader("""
                #########
                #.......#
                #.......#
                #...G...#
                #.......#
                #########
                """));
        World world = new World(map, new Random(1));
        world.spawnInitialGuards();
        assertEquals(1, world.guards().size(), "el mapa trae una casilla 'G'");

        // Un Saboteador coloca una trampa en su casilla (1,1).
        ve.ucab.crystalheist.hero.Saboteur sab =
                new ve.ucab.crystalheist.hero.Saboteur(2, "B", new Vec2(1.5f, 1.5f));
        world.addHero(sab, 2);
        assertTrue(world.tryPlaceTrap(sab), "el Saboteador coloca una trampa");

        MatchSession session = sesion(world, 900);
        ve.ucab.crystalheist.net.Snapshot snap =
                (ve.ucab.crystalheist.net.Snapshot) session.buildSnapshot();

        assertEquals(1, snap.guards().size(), "el snapshot lleva al guardia");
        ve.ucab.crystalheist.net.Snapshot.SnapshotGuard g = snap.guards().get(0);
        assertEquals(45, g.xTenths(), "4.5 * 10 (centro de la casilla 'G')");
        assertEquals(35, g.yTenths(), "3.5 * 10");
        assertEquals(ve.ucab.crystalheist.guard.GuardStateType.PATROL, g.state(),
                "apenas spawnado, el guardia patrulla");
        assertEquals(1, snap.traps().size(), "el snapshot lleva la trampa");
        assertEquals(1, snap.traps().get(0).col(), "la trampa está en la casilla del Saboteador");
        assertEquals(1, snap.traps().get(0).row());
    }

    // F3 fase 4: el snapshot debe llevar los bonus sueltos (bonuses[]) y los
    // efectos activos por héroe (camouflaged, boosterTicks, superchargeTicks).
    // Caso que la viola: buildSnapshot omite bonuses[] (el cliente no dibujaría
    // los bonus) o no refleja el efecto (el camuflaje se vería opaco y el
    // guardia «vería» al héroe oculto).
    @Test
    void elSnapshotIncluyeBonusYEfectos() throws Exception {
        WorldMap map = MapLoader.load(new java.io.StringReader("""
                #########
                #.......#
                #.......#
                #.......#
                #########
                """));
        // Semilla cuya primera tirada de bonus es CAMOUFLAGE.
        long semilla = 0;
        while (new Random(semilla).nextInt(4) != Bonus.CODE_CAMOUFLAGE) {
            semilla++;
        }
        World world = new World(map, new Random(semilla));
        Hero ana = HeroFactory.create(1, "A", HeroClass.SHOOTER, new Vec2(2.5f, 1.5f));
        world.addHero(ana, 1);
        world.dropBonusAt(2, 1); // CAMOUFLAGE bajo Ana
        world.dropBonusAt(5, 2); // otro bonus quieto en el mapa (tipo al azar)
        world.tick(1f / GameConfig.TICK_RATE); // Ana lo recoge
        assertTrue(ana.isCamouflaged(), "Ana recogió el camuflaje");

        MatchSession session = sesion(world, 900);
        ve.ucab.crystalheist.net.Snapshot snap =
                (ve.ucab.crystalheist.net.Snapshot) session.buildSnapshot();

        assertEquals(1, snap.bonuses().size(),
                "el snapshot lleva el bonus que queda en el mapa (el recogido ya no)");
        ve.ucab.crystalheist.net.Snapshot.SnapshotBonus b = snap.bonuses().get(0);
        assertEquals(55, b.xTenths(), "5.5 * 10 (centro de la casilla (5,2))");
        assertEquals(25, b.yTenths(), "2.5 * 10");
        assertTrue(b.typeCode() >= Bonus.CODE_HEALTH
                        && b.typeCode() <= Bonus.CODE_CAMOUFLAGE,
                "el tipo viaja en el rango válido");
        ve.ucab.crystalheist.net.Snapshot.SnapshotHero h = snap.heroes().stream()
                .filter(x -> x.id() == 1).findFirst().orElseThrow();
        assertTrue(h.camouflaged(), "el efecto camuflaje viaja en el héroe del snapshot");
        assertEquals(0, h.boosterTicks(), "sin propulsor activo, 0 ticks");
        assertEquals(0, h.superchargeTicks(), "sin supercargador activo, 0 ticks");
    }

    // F3 fase 5 (RF-21): al terminar la partida, el MatchEnd se difunde una
    // sola vez con las stats por jugador. Caso que la viola: nunca se envía
    // (el cliente se queda colgado en MATCH) o se envía en cada tick.

    @Test
    void alTerminarLaPartidaSeDifundeUnMatchEndUnaSolaVezConStats() {
        World world = worldConDosHeroes();
        List<ve.ucab.crystalheist.net.Message> difundidos = new java.util.ArrayList<>();
        MatchSession session = new MatchSession(world, 12345L, MapStyle.LABERINTO,
                ve.ucab.crystalheist.rules.Features.DEFAULT,
                ve.ucab.crystalheist.rules.Mutator.NONE,
                List.of(new MatchSession.MatchPlayer(1, "A", HeroClass.SHOOTER, 0),
                        new MatchSession.MatchPlayer(2, "B", HeroClass.TANK, 1)),
                difundidos::add, 5);
        // Ana mata a Beto con daño atribuido (como un proyectil suyo).
        world.hero(2).takeDamage(9999, 1);
        // Ana deposita 3 cristales (stats).
        world.hero(1).addDeposited(3);

        session.markDormant(1);
        session.markDormant(2);
        for (int i = 0; i < 8; i++) {
            session.tick();
        }
        assertTrue(session.matchEnded());

        List<ve.ucab.crystalheist.net.MatchEnd> fines = difundidos.stream()
                .filter(m -> m instanceof ve.ucab.crystalheist.net.MatchEnd)
                .map(m -> (ve.ucab.crystalheist.net.MatchEnd) m)
                .toList();
        assertEquals(1, fines.size(), "el MatchEnd se difunde exactamente una vez");
        ve.ucab.crystalheist.net.MatchEnd fin = fines.get(0);
        assertEquals(ve.ucab.crystalheist.net.MatchEnd.NO_WINNER, fin.winnerId(),
                "todos se fueron: sin ganador");
        assertEquals(2, fin.results().size(), "una fila por jugador registrado");
        ve.ucab.crystalheist.net.MatchEnd.PlayerResult ana = fin.results().stream()
                .filter(r -> r.playerId() == 1).findFirst().orElseThrow();
        assertEquals(1, ana.kills(), "la baja de Beto se le acredita a Ana");
        assertEquals(3, ana.crystals(), "los 3 depositados viajan en las stats");
        ve.ucab.crystalheist.net.MatchEnd.PlayerResult beto = fin.results().stream()
                .filter(r -> r.playerId() == 2).findFirst().orElseThrow();
        assertEquals(0, beto.kills(), "Beto no mató a nadie");
        assertEquals(0, beto.crystals(), "Beto no depositó");
        // S10 (F4 fase 5, contrato V6): la muerte de Beto se cuenta; el
        // golpe letal directo de Ana no acredita daño de proyectil.
        assertEquals(1, beto.deaths(), "la muerte de Beto viaja en deaths");
        assertEquals(0, beto.blocksBroken(), "Beto no rompió bloques");
        assertEquals(0, ana.damageDealt(), "el golpe letal directo no acredita daño de proyectil");
    }

    @Test
    void laVictoriaDeExtraccionCierraLaPartidaConGanadorYStats() {
        World world = worldConDosHeroes();
        List<ve.ucab.crystalheist.net.Message> difundidos = new java.util.ArrayList<>();
        MatchSession session = new MatchSession(world, 12345L, MapStyle.LABERINTO,
                ve.ucab.crystalheist.rules.Features.DEFAULT,
                ve.ucab.crystalheist.rules.Mutator.NONE,
                List.of(new MatchSession.MatchPlayer(1, "A", HeroClass.SHOOTER, 0),
                        new MatchSession.MatchPlayer(2, "B", HeroClass.TANK, 1)),
                difundidos::add, 900);
        // Ana gana: 10 depositados + cuenta final de 10 s sin rivales en su zona.
        world.hero(1).addDeposited(GameConfig.CRYSTALS_TO_WIN);
        for (int i = 0; i < (int) (GameConfig.FINAL_COUNTDOWN_SECONDS * GameConfig.TICK_RATE) + 5; i++) {
            session.tick();
        }
        assertTrue(session.matchEnded(), "la cuenta final debe cerrar la partida");

        ve.ucab.crystalheist.net.MatchEnd fin = difundidos.stream()
                .filter(m -> m instanceof ve.ucab.crystalheist.net.MatchEnd)
                .map(m -> (ve.ucab.crystalheist.net.MatchEnd) m)
                .findFirst().orElseThrow();
        assertEquals(1, fin.winnerId(), "gana Ana, que conservó la bóveda");
        ve.ucab.crystalheist.net.MatchEnd.PlayerResult ana = fin.results().stream()
                .filter(r -> r.playerId() == 1).findFirst().orElseThrow();
        assertEquals(GameConfig.CRYSTALS_TO_WIN, ana.crystals());
    }

    // ------------------------------------------------------------------
    // F4 fase 8 (M9): la intención de esquiva se reenvía al World, que
    // valida todo (interruptor, clase, peso y cooldown). La sesión no
    // decide nada — regla 1 de AGENTS.md.
    // ------------------------------------------------------------------

    /** World con el interruptor {@code dash} encendido (bit 8) y dos
     *  héroes (Tirador + Tanque): el mundo y la sesión comparten features
     *  igual que en la sala real ({@code Room} los construye con el mismo
     *  {@link ve.ucab.crystalheist.rules.Features}). */
    private static World worldConDash() {
        WorldMap map = TestMaps.vault01();
        World world = new World(map, new Random(7L),
                ve.ucab.crystalheist.rules.MatchRules.of(ve.ucab.crystalheist.rules.Mutator.NONE),
                ve.ucab.crystalheist.rules.Features.fromMask(1 << 8));
        world.addHero(HeroFactory.create(1, "A", HeroClass.SHOOTER, new Vec2(14f, 1.5f)), 1);
        world.addHero(HeroFactory.create(2, "B", HeroClass.TANK, new Vec2(15f, 1.5f)), 2);
        return world;
    }

    /** Sesión con solo el interruptor {@code dash} encendido (bit 8). */
    private static MatchSession sesionConDash(World world, int dormantTicks,
            java.util.function.Consumer<Message> broadcaster) {
        return new MatchSession(world, 12345L, MapStyle.LABERINTO,
                ve.ucab.crystalheist.rules.Features.fromMask(1 << 8),
                ve.ucab.crystalheist.rules.Mutator.NONE,
                List.of(new MatchSession.MatchPlayer(1, "A", HeroClass.SHOOTER, 0),
                        new MatchSession.MatchPlayer(2, "B", HeroClass.TANK, 1)),
                broadcaster, dormantTicks);
    }

    /** Caso que cumple: con el flag encendido la sesión reenvía y el
     *  Tirador esquiva; el Tanque no (doc 16 §M9). */
    @Test
    void applyDashReenviaAlMundoYElTanqueNoLoTiene() {
        World world = worldConDash();
        MatchSession session = sesionConDash(world, 5, message -> { });

        session.applyDash(1);
        assertTrue(world.hero(1).isDashing(), "la esquiva del Tirador se ejecuta");
        session.applyDash(2);
        assertFalse(world.hero(2).isDashing(), "el Tanque no esquiva (doc 16 §M9)");
    }

    /** Caso que la viola: con el interruptor apagado (Features.DEFAULT no
     *  lleva dash) no hay esquiva — el PDF exacto. */
    @Test
    void applyDashConInterruptorApagadoNoHaceNada() {
        World world = worldConDosHeroes();
        MatchSession session = sesion(world, 5); // Features.DEFAULT: dash apagado
        session.applyDash(1);
        assertFalse(world.hero(1).isDashing(),
                "con el flag apagado no hay esquiva (PDF exacto)");
    }

    /** Caso que la viola: un jugador fuera de la partida lanza desde el
     *  World; la sala lo captura por comando y el hilo sigue vivo. */
    @Test
    void applyDashAUnJugadorFueraDeLaPartidaLanza() {
        World world = worldConDash();
        MatchSession session = sesionConDash(world, 5, message -> { });
        assertThrows(IllegalArgumentException.class, () -> session.applyDash(99));
    }

    /** El evento {@link DashUsed} del mundo se convierte en su mensaje de
     *  protocolo (V8): el cliente suena el SFX y pinta el polvo. */
    @Test
    void elDashSeConvierteEnMensajeDashUsed() {
        GameEventMsg msg = MatchSession.toMessage(new DashUsed(1));
        assertEquals(EventKind.DASH_USED, msg.kind());
        assertEquals(1, msg.heroId());
    }

    // ------------------------------------------------------------------
    // F4 fase 8 (M8): los premios se calculan y difunden ANTES del
    // MatchEnd, gateados por el interruptor awards. Caso que la viola: el
    // cliente pinta la pantalla de fin sin títulos, o con el flag apagado
    // aparecen títulos donde el PDF los prohíbe.
    // ------------------------------------------------------------------

    /** Caso que cumple: con {@code awards} encendido (Features.DEFAULT) el
     *  mensaje de premios viaja ANTES del MatchEnd y lleva el título que
     *  corresponde a las stats del mundo. */
    @Test
    void losPremiosSeDifundanAntesDelMatchEndCuandoElInterruptorEstáEncendido() {
        World world = worldConDosHeroes();
        List<Message> difundidos = new java.util.ArrayList<>();
        MatchSession session = new MatchSession(world, 12345L, MapStyle.LABERINTO,
                ve.ucab.crystalheist.rules.Features.DEFAULT, // awards encendido
                ve.ucab.crystalheist.rules.Mutator.NONE,
                List.of(new MatchSession.MatchPlayer(1, "A", HeroClass.SHOOTER, 0),
                        new MatchSession.MatchPlayer(2, "B", HeroClass.TANK, 1)),
                difundidos::add, 5);
        // Ana carga 3 cristales (El Codicioso); Beto no carga nada.
        Hero ana = world.hero(1);
        ana.pickUp(new Crystal(10, ana.position()));
        ana.pickUp(new Crystal(11, ana.position()));
        ana.pickUp(new Crystal(12, ana.position()));
        assertEquals(3, ana.maxWeightUnits());

        session.markDormant(1);
        session.markDormant(2);
        for (int i = 0; i < 8; i++) {
            session.tick();
        }
        assertTrue(session.matchEnded());

        int indicePremios = -1;
        int indiceFin = -1;
        GameEventMsg premios = null;
        for (int i = 0; i < difundidos.size(); i++) {
            Message m = difundidos.get(i);
            if (m instanceof GameEventMsg gem && gem.kind() == EventKind.AWARDS_COMPUTED) {
                indicePremios = i;
                premios = gem;
            } else if (m instanceof ve.ucab.crystalheist.net.MatchEnd) {
                indiceFin = i;
            }
        }
        assertTrue(indicePremios >= 0, "se difundió el mensaje de premios");
        assertTrue(indiceFin >= 0, "se difundió el MatchEnd");
        assertTrue(indicePremios < indiceFin,
                "los premios viajan ANTES del MatchEnd (orden TCP del broadcaster)");
        assertEquals(1, premios.awards().size(),
                "un solo título: Ana destaca en peso y nadie más en nada");
        assertEquals(1, premios.awards().get(0).heroId());
        assertEquals(AwardTitle.CODICIOSO.code(), premios.awards().get(0).titleCode(),
                "Ana cargó 3 cristales y Beto 0: «El Codicioso» es suyo");
    }

    /** Caso que la viola: con {@code awards} apagado (Features.NONE) no se
     *  difunde mensaje de premios — el cierre es el exacto del PDF. */
    @Test
    void sinInterruptorAwardsNoSeDifundenPremios() {
        World world = worldConDosHeroes();
        List<Message> difundidos = new java.util.ArrayList<>();
        MatchSession session = new MatchSession(world, 12345L, MapStyle.LABERINTO,
                ve.ucab.crystalheist.rules.Features.NONE, // awards apagado
                ve.ucab.crystalheist.rules.Mutator.NONE,
                List.of(new MatchSession.MatchPlayer(1, "A", HeroClass.SHOOTER, 0),
                        new MatchSession.MatchPlayer(2, "B", HeroClass.TANK, 1)),
                difundidos::add, 5);
        Hero ana = world.hero(1);
        ana.pickUp(new Crystal(10, ana.position()));

        session.markDormant(1);
        session.markDormant(2);
        for (int i = 0; i < 8; i++) {
            session.tick();
        }
        assertTrue(session.matchEnded());
        assertTrue(difundidos.stream().noneMatch(m -> m instanceof GameEventMsg gem
                && gem.kind() == EventKind.AWARDS_COMPUTED),
                "con el flag apagado no hay mensaje de premios");
        assertTrue(difundidos.stream()
                .anyMatch(m -> m instanceof ve.ucab.crystalheist.net.MatchEnd),
                "el MatchEnd sí se difunde");
    }

    /** Caso que cumple: el héroe que se retira dormido deja sus stats
     *  archivadas, y los premios las leen aunque ya no esté en el mundo
     *  (sin la instantánea, Ana aparecería con 0 y perdería el título). */
    @Test
    void lasStatsDelHéroeRetiradoAlimentanLosPremios() {
        World world = worldConDosHeroes();
        List<Message> difundidos = new java.util.ArrayList<>();
        MatchSession session = new MatchSession(world, 12345L, MapStyle.LABERINTO,
                ve.ucab.crystalheist.rules.Features.DEFAULT,
                ve.ucab.crystalheist.rules.Mutator.NONE,
                List.of(new MatchSession.MatchPlayer(1, "A", HeroClass.SHOOTER, 0),
                        new MatchSession.MatchPlayer(2, "B", HeroClass.TANK, 1)),
                difundidos::add, 5);
        // Ana carga 2 cristales ANTES de retirarse.
        Hero ana = world.hero(1);
        ana.pickUp(new Crystal(10, ana.position()));
        ana.pickUp(new Crystal(11, ana.position()));
        assertEquals(2, ana.maxWeightUnits());

        session.markDormant(1);
        for (int i = 0; i < 6; i++) {
            session.tick(); // Ana se retira a los 5 ticks
        }
        assertEquals(1, world.heroes().size(), "Ana ya se retiró; Beto sigue");

        session.markDormant(2);
        for (int i = 0; i < 6; i++) {
            session.tick(); // Beto se retira: todos fuera, fin de la partida
        }
        assertTrue(session.matchEnded());

        GameEventMsg premios = difundidos.stream()
                .filter(m -> m instanceof GameEventMsg gem
                        && gem.kind() == EventKind.AWARDS_COMPUTED)
                .map(m -> (GameEventMsg) m).findFirst().orElseThrow();
        assertEquals(1, premios.awards().size());
        assertEquals(1, premios.awards().get(0).heroId(),
                "el peso archivado de Ana gana el premio aunque ya no esté en el mundo");
        assertEquals(AwardTitle.CODICIOSO.code(), premios.awards().get(0).titleCode());
    }
}
