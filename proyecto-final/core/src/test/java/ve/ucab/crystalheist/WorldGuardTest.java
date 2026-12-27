package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.combat.Trap;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.HeroDamaged;
import ve.ucab.crystalheist.event.TrapExploded;
import ve.ucab.crystalheist.event.TrapPlaced;
import ve.ucab.crystalheist.guard.Guard;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.hero.Saboteur;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.MapStyle;
import ve.ucab.crystalheist.map.RuleBasedMapGenerator;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Integración de guardias y trampas en el {@link World} (fase 3 de F3):
 * aparición inicial, escalado a los 90 s, trampas (disparo, radio, dueño a
 * salvo, daño a guardias), proyectiles que abaten guardias, validación del
 * muro artificial contra las rutas de patrulla (tarea 3.9) y reaparición de
 * guardias abatidos (05 §5).
 */
class WorldGuardTest {

    private static final float DT = 1f / 30f;

    /**
     * Sala abierta 13x9 con dos casillas de guardia (3,3) y (9,3), spawns
     * a/b/c, Núcleo en (6,5) y sin zonas: abierta (sin cuellos de botella)
     * para que las pruebas de muro sean deterministas.
     */
    private static final String MAPA_SALA = """
            #############
            #...........#
            #...........#
            #..G.....G..#
            #...........#
            #..a..C..b..#
            #...........#
            #.....c.....#
            #############
            """;

    private World world;

    @BeforeEach
    void preparar() throws Exception {
        WorldMap map = MapLoader.load(new StringReader(MAPA_SALA));
        world = new World(map, new Random(42));
        world.spawnInitialGuards();
    }

    private static boolean tieneEvento(List<GameEvent> eventos, Class<? extends GameEvent> tipo) {
        return eventos.stream().anyMatch(tipo::isInstance);
    }

    // --- Aparición inicial ------------------------------------------------

    /** Un guardia por cada casilla 'G'; spawnInitialGuards es idempotente. */
    @Test
    void spawnInitialGuardsColocaUnGuardiaPorCadaCeldaG() {
        assertEquals(2, world.guards().size(), "el mapa trae dos casillas 'G'");
        world.spawnInitialGuards(); // segunda llamada: no duplica
        assertEquals(2, world.guards().size(), "spawnInitialGuards es idempotente");
    }

    /** El modo solo (sin spawnInitialGuards) no tiene guardias ni escalado. */
    @Test
    void sinSpawnInitialGuardsNoHayGuardiasNiEscalado() throws Exception {
        WorldMap map = MapLoader.load(new StringReader(MAPA_SALA));
        World solo = new World(map, new Random(42));
        assertEquals(0, solo.guards().size(), "el modo solo no spawna guardias");
        for (int i = 0; i < 100; i++) {
            solo.tick(1f); // 100 s > 90 s de intervalo: sin guardias, no escala
        }
        assertEquals(0, solo.guards().size(), "el modo solo no escala guardias");
    }

    // --- Escalado ---------------------------------------------------------

    /** +1 guardia cada 90 s hasta el tope de 4 (01 §4.5), en mapa generado. */
    @Test
    void elEscaladoAgregaGuardiasCada90SegundosHastaElTope() {
        WorldMap map = RuleBasedMapGenerator.standard()
                .generate(20261226L, MapStyle.LABERINTO).map();
        World mundo = new World(map, new Random(20261226L));
        mundo.spawnInitialGuards();
        assertEquals(2, mundo.guards().size(), "el mapa generado trae dos casillas 'G'");

        for (int i = 0; i < 90; i++) {
            mundo.tick(1f); // 90 s
        }
        assertEquals(3, mundo.guards().size(), "a los 90 s entra un guardia más");
        for (int i = 0; i < 90; i++) {
            mundo.tick(1f); // 180 s
        }
        assertEquals(4, mundo.guards().size(), "a los 180 s entra otro");
        for (int i = 0; i < 90; i++) {
            mundo.tick(1f); // 270 s
        }
        assertEquals(GameConfig.GUARD_MAX_COUNT, mundo.guards().size(),
                "se respeta el tope de " + GameConfig.GUARD_MAX_COUNT);
    }

    // --- Trampas ----------------------------------------------------------

    /** La trampa nace en la casilla del Saboteador y respeta el tope de 3. */
    @Test
    void laTrampaSeColocaEnLaCasillaDelSaboteadorYRespetaElTope() {
        Saboteur sab = new Saboteur(3, "Carmen", new Vec2(6.5f, 3.5f)); // (6,3) es piso
        world.addHero(sab, 3);

        assertTrue(world.tryPlaceTrap(sab));
        assertEquals(1, world.traps().size());
        Trap trampa = world.traps().get(0);
        assertEquals(6, trampa.col());
        assertEquals(3, trampa.row());
        assertEquals(3, trampa.ownerHeroId(), "la trampa registra a su dueño");
        assertTrue(tieneEvento(world.drainEvents(), TrapPlaced.class));

        assertTrue(world.tryPlaceTrap(sab));
        assertTrue(world.tryPlaceTrap(sab));
        assertEquals(GameConfig.TRAP_MAX_ACTIVE, world.traps().size());
        assertFalse(world.tryPlaceTrap(sab),
                "al llenarse el tope de " + GameConfig.TRAP_MAX_ACTIVE + " rechaza sin desalojo");
        assertEquals(GameConfig.TRAP_MAX_ACTIVE, world.traps().size(), "el rechazo no desaloja");
    }

    /** La trampa explota con la entrada de un rival: lo daña y no daña al dueño. */
    @Test
    void laTrampaExplotaConUnRivalYNoDanaAlDueno() {
        Saboteur sab = new Saboteur(3, "Carmen", new Vec2(6.5f, 3.5f));
        world.addHero(sab, 3);
        assertTrue(world.tryPlaceTrap(sab)); // trampa en (6,3)

        // Un rival pisa la casilla del Saboteador (la trampa queda bajo ambos).
        Hero rival = HeroFactory.create(4, "Beto", HeroClass.SHOOTER, new Vec2(6.5f, 3.5f));
        world.addHero(rival, 1);
        world.drainEvents();

        world.tick(DT);
        assertEquals(0, world.traps().size(), "la trampa se retira al explotar");
        assertTrue(tieneEvento(world.drainEvents(), TrapExploded.class));
        assertEquals(GameConfig.SHOOTER_MAX_HP - GameConfig.TRAP_DAMAGE, rival.hp(),
                "el rival recibe " + GameConfig.TRAP_DAMAGE + " de daño");
        assertEquals(GameConfig.SABOTEUR_MAX_HP, sab.hp(), "el dueño no se daña a sí mismo");
    }

    /** La trampa sí daña a un guardia (RF-16, 05 §5). */
    @Test
    void laTrampaDanaAUnGuardia() {
        Saboteur sab = new Saboteur(3, "Carmen", new Vec2(6.5f, 1.5f)); // (6,1) es piso
        world.addHero(sab, 3);
        assertTrue(world.tryPlaceTrap(sab)); // trampa en (6,1)
        sab.setPosition(new Vec2(1.5f, 7.5f)); // el dueño se aleja (fuera del radio)

        Guard g = world.guards().get(0);
        g.setPosition(new Vec2(6.5f, 1.5f)); // el guardia pisa la trampa
        world.drainEvents();

        world.tick(DT);
        assertEquals(0, world.traps().size());
        assertTrue(tieneEvento(world.drainEvents(), TrapExploded.class));
        assertEquals(GameConfig.GUARD_MAX_HP - GameConfig.TRAP_DAMAGE, g.hp(),
                "la trampa daña a los guardias (sí están en el radio)");
    }

    // --- Proyectiles contra guardias --------------------------------------

    /** Un disparo abate daño al guardia (RF-16): los proyectiles lo golpean. */
    @Test
    void losProyectilesDananAUnGuardia() {
        Guard g = world.guards().get(0); // en (3.5,3.5)
        Hero shooter = HeroFactory.create(2, "Ana", HeroClass.SHOOTER, new Vec2(1.5f, 3.5f));
        world.addHero(shooter, 1);

        assertTrue(world.shoot(2, new Vec2(1f, 0f)), "el Tirador dispara al este");
        world.drainEvents();
        for (int i = 0; i < 15; i++) {
            world.tick(DT);
        }
        assertEquals(GameConfig.GUARD_MAX_HP - GameConfig.SHOOTER_PRIMARY_DAMAGE, g.hp(),
                "un impacto de proyectil causa " + GameConfig.SHOOTER_PRIMARY_DAMAGE);
    }

    // --- Validación del muro contra rutas de patrulla (3.9) ---------------

    /** El muro se rechaza sobre la casilla de un guardia (lo congelaría). */
    @Test
    void elMuroSeRechazaSobreLaCasillaDeUnGuardia() {
        Guard g = world.guards().get(0); // en (3.5,3.5) -> casilla (3,3)
        int col = (int) Math.floor(g.position().x());
        int row = (int) Math.floor(g.position().y());
        assertFalse(world.tryPlaceArtificialWall(new Vec2(col, row)),
                "un muro sobre un guardia congela su A* (origen no pisable)");
        assertEquals(0, world.countArtificialWalls(), "el muro rechazado no queda en la retícula");
    }

    /** El muro se rechaza si cierra la ruta de patrulla de un guardia (3.9). */
    @Test
    void elMuroSeRechazaSiCierraUnaRutaDePatrulla() {
        Guard g = world.guards().get(0);
        Vec2 wp = g.route().waypointAt(0);
        assertNotNull(wp, "la ruta de patrulla tiene al menos un waypoint");
        int wpCol = (int) Math.floor(wp.x());
        int wpRow = (int) Math.floor(wp.y());
        assertFalse(world.tryPlaceArtificialWall(new Vec2(wpCol, wpRow)),
                "murar un waypoint de patrulla cierra la ruta (tarea 3.9)");
        assertEquals(0, world.countArtificialWalls(), "el muro rechazado no queda en la retícula");
    }

    /** Un muro irrelevante (no waypoint, no cuello de botella) se acepta con guardias. */
    @Test
    void elMuroIrrelevanteSeAceptaConGuardias() {
        boolean colocado = false;
        for (int row = 1; row < 8 && !colocado; row++) {
            for (int col = 1; col < 12 && !colocado; col++) {
                if (world.isWalkable(col, row)
                        && world.tryPlaceArtificialWall(new Vec2(col, row))) {
                    colocado = true;
                }
            }
        }
        assertTrue(colocado, "la sala abierta admite al menos un muro irrelevante");
        assertEquals(1, world.countArtificialWalls());
    }

    // --- Muerte y reaparición de guardias ---------------------------------

    /** Un guardia abatido reaparece a los 8 s en su punto de patrulla (05 §5). */
    @Test
    void unGuardiaAbatidoReapareceEnSuPuntoDePatrulla() {
        Guard g = world.guards().get(0);
        Vec2 spawn = g.spawnCell();
        g.takeDamage(GameConfig.GUARD_MAX_HP); // lo abate
        world.tick(1f); // procesa la muerte: beginDeath arranca la cuenta
        assertTrue(g.isDead(), "un guardia a 0 HP está muerto");

        int safety = 0;
        while (g.isDead() && safety < 20) {
            world.tick(1f);
            safety++;
        }
        assertFalse(g.isDead(), "el guardia reaparece tras ~8 s (05 §5)");
        assertEquals(GameConfig.GUARD_MAX_HP, g.hp(), "reaparece con HP completo");
        assertEquals(spawn.x(), g.position().x(), 1e-3f, "reaparece en su punto de patrulla");
        assertEquals(spawn.y(), g.position().y(), 1e-3f);
    }

    /** La explosión de trampa emite HeroDamaged por cada rival dañado. */
    @Test
    void laExplosionDeTrampaEmiteHeroDamaged() {
        Saboteur sab = new Saboteur(3, "Carmen", new Vec2(6.5f, 3.5f));
        world.addHero(sab, 3);
        assertTrue(world.tryPlaceTrap(sab));
        Hero rival = HeroFactory.create(4, "Beto", HeroClass.SHOOTER, new Vec2(6.5f, 3.5f));
        world.addHero(rival, 1);
        world.drainEvents();

        world.tick(DT);
        List<GameEvent> eventos = world.drainEvents();
        assertTrue(tieneEvento(eventos, TrapExploded.class));
        assertTrue(tieneEvento(eventos, HeroDamaged.class),
                "el daño a rivales se notifica con HeroDamaged");
    }
}