package ve.ucab.crystalheist.ability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.event.AbilityUsed;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.WallRejected;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.hero.Saboteur;
import ve.ucab.crystalheist.hero.Shooter;
import ve.ucab.crystalheist.hero.Tank;
import ve.ucab.crystalheist.map.ArtificialWall;
import ve.ucab.crystalheist.map.DestructibleBlock;
import ve.ucab.crystalheist.map.FloorTile;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests de las habilidades especiales (fase 2, RF-06): cooldowns por clase
 * (DoD c) y validación por conectividad del muro del Saboteador (DoD d).
 */
class AbilityTest {

    private static final float DT = 1f / 30f;

    /** Mapa abierto: cualquier celda central es objetivo válido de un muro. */
    private static final String MAPA_ABIERTO = """
            ################
            #1.......#...2.#
            #...a...C....3.#
            #.b.......c....#
            ################
            """;

    /**
     * Mapa con un estrechamiento: el muro en la col 8 solo deja pasar por
     * la celda (8,4). Taparla desconecta a los spawns b y c del Núcleo.
     */
    private static final String MAPA_ESTRECHO = """
            ###############
            #1......#....2#
            #.......#.....#
            #.......#.....#
            #.a..C......b.#
            #.......#.....#
            #.......#....c#
            #.......#....3#
            ###############
            """;

    private static World worldCon(String mapa) {
        WorldMap map;
        try {
            map = MapLoader.load(new StringReader(mapa));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        return new World(map, new Random(42));
    }

    private static boolean tieneEvento(List<GameEvent> eventos, Class<? extends GameEvent> tipo) {
        return eventos.stream().anyMatch(tipo::isInstance);
    }

    /** DoD (c): el Tirador usa su habilidad al inicio y al vencer el cooldown, no antes. */
    @Test
    void elTiradorRespetaElCooldownDeSuHabilidad() {
        World world = worldCon(MAPA_ABIERTO);
        Hero hero = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(3.5f, 2.5f));
        world.addHero(hero, 1);

        assertTrue(world.activateAbility(1), "con el cooldown vencido debe activarse");
        assertTrue(tieneEvento(world.drainEvents(), AbilityUsed.class));

        world.tick(DT);
        assertFalse(world.activateAbility(1),
                "a " + DT + " s del intento aún no venció el cooldown de 6 s");
        world.tick(5f); // t = ~5,03 s < 6 s
        assertFalse(world.activateAbility(1));
        world.tick(1f); // t = ~6,03 s >= 6 s
        assertTrue(world.activateAbility(1));
    }

    /** DoD (c): el Tanque respeta su cooldown de 9 s. */
    @Test
    void elTanqueRespetaElCooldownDeSuHabilidad() {
        World world = worldCon(MAPA_ABIERTO);
        Hero hero = HeroFactory.create(1, "Beto", HeroClass.TANK, new Vec2(3.5f, 3.5f));
        world.addHero(hero, 1);

        assertTrue(world.activateAbility(1));
        world.drainEvents();

        world.tick(8f);
        assertFalse(world.activateAbility(1), "a 8 s del intento faltan 1 s de cooldown");
        world.tick(1f); // t = 9 s
        assertTrue(world.activateAbility(1), "vencidos los 9 s debe activarse");
    }

    /**
     * DoD (c) + decisión 6: el Saboteador respeta su cooldown de 10 s, y el
     * cooldown se consume al intentar incluso si el muro se rechaza.
     */
    @Test
    void elSaboteadorRespetaElCooldownInclusoCuandoElMuroSeRechaza() {
        World world = worldCon(MAPA_ESTRECHO);
        // Mira hacia el estrechamiento (8,4): ahí su muro se rechaza.
        Saboteur sab = new Saboteur(1, "Carmen", new Vec2(9.5f, 4.5f));
        sab.setMoveIntent(new Vec2(-1f, 0f));
        world.addHero(sab, 1);

        assertFalse(world.activateAbility(1), "el muro en (8,4) desconecta spawns");
        List<GameEvent> eventos = world.drainEvents();
        assertTrue(tieneEvento(eventos, WallRejected.class));
        assertFalse(tieneEvento(eventos, AbilityUsed.class),
                "un muro rechazado no emite AbilityUsed");

        // El intento consumió el cooldown: a mitad de camino sigue bloqueado.
        world.tick(5f);
        assertFalse(world.activateAbility(1), "un intento rechazado también consume el cooldown");
        world.drainEvents();

        // A los 10 s vuelve a estar listo y un objetivo seguro se acepta.
        world.tick(5f);
        sab.setPosition(new Vec2(2.5f, 5.5f));
        sab.setMoveIntent(new Vec2(1f, 0f)); // objetivo (3,5): no corta rutas
        assertTrue(world.activateAbility(1), "vencido el cooldown el muro seguro se coloca");
        assertInstanceOf(ArtificialWall.class, world.tileAt(3, 5));
    }

    /** DoD (d): rechazado si el muro desconecta un Spawn del Núcleo. */
    @Test
    void elMuroSeRechazaSiDesconectaUnSpawnDelNucleo() {
        World world = worldCon(MAPA_ESTRECHO);
        Saboteur sab = new Saboteur(1, "Carmen", new Vec2(9.5f, 4.5f));
        sab.setMoveIntent(new Vec2(-1f, 0f)); // objetivo (8,4): la única puerta
        world.addHero(sab, 1);

        assertFalse(world.activateAbility(1));
        List<GameEvent> eventos = world.drainEvents();
        assertTrue(tieneEvento(eventos, WallRejected.class));
        // La retícula quedó intacta y la conectividad sigue en pie.
        assertInstanceOf(FloorTile.class, world.tileAt(8, 4));
        assertEquals(0, world.countArtificialWalls());
        assertTrue(world.connected(new Vec2(12f, 4f), new Vec2(5f, 4f)),
                "b (12,4) sigue llegando al Núcleo (5,4)");
    }

    /** DoD (d): aceptado si el mapa se mantiene conectado (Spawn→Núcleo→Zona). */
    @Test
    void elMuroSeAceptaSiElMapaSeMantieneConectado() {
        World world = worldCon(MAPA_ESTRECHO);
        Saboteur sab = new Saboteur(1, "Carmen", new Vec2(2.5f, 5.5f));
        sab.setMoveIntent(new Vec2(1f, 0f)); // objetivo (3,5): no corta ninguna ruta
        world.addHero(sab, 1);

        assertTrue(world.activateAbility(1));
        List<GameEvent> eventos = world.drainEvents();
        assertTrue(tieneEvento(eventos, AbilityUsed.class));
        assertFalse(tieneEvento(eventos, WallRejected.class));
        assertInstanceOf(ArtificialWall.class, world.tileAt(3, 5));
        assertEquals(1, world.countArtificialWalls());
    }

    /** Tope de muros: con MAX_ARTIFICIAL_WALLS activos, otro se rechaza. */
    @Test
    void elTopeDeMurosArtificialesSeRespeta() {
        World world = worldCon(MAPA_ESTRECHO);
        // Llenamos el tope colocando muros directamente en la retícula.
        world.placeTile(1, 2, ArtificialWall.INSTANCE);
        world.placeTile(3, 2, ArtificialWall.INSTANCE);
        world.placeTile(5, 2, ArtificialWall.INSTANCE);

        Saboteur sab = new Saboteur(1, "Carmen", new Vec2(2.5f, 5.5f));
        sab.setMoveIntent(new Vec2(1f, 0f)); // objetivo (3,5): conctivo, pero ya no hay cupo
        world.addHero(sab, 1);

        assertFalse(world.activateAbility(1),
                "con " + GameConfig.MAX_ARTIFICIAL_WALLS + " muros activos no hay cupo");
        assertEquals(GameConfig.MAX_ARTIFICIAL_WALLS, world.countArtificialWalls());
        assertInstanceOf(FloorTile.class, world.tileAt(3, 5));
    }

    /**
     * RF-06b: el escudo del Tanque absorbe antes que el HP y expira a su
     * tiempo (reloj del mundo).
     */
    @Test
    void elEscudoDelTanqueAbsorbeDañoYExpira() {
        World world = worldCon(MAPA_ABIERTO);
        Tank tank = new Tank(1, "Beto", new Vec2(3.5f, 3.5f));
        world.addHero(tank, 1);

        assertTrue(world.activateAbility(1));
        assertNotNull(tank.shield(), "la habilidad instala el escudo");
        assertTrue(tank.isCharging(), "la habilidad inicia la embestida");

        // 60 de daño, la capacidad total del escudo: el HP queda intacto.
        tank.takeDamage(GameConfig.SHIELD_ABSORB);
        assertEquals(GameConfig.TANK_MAX_HP, tank.hp());

        // 20 más: el escudo (ya vacío) no absorbe, todo va al HP.
        tank.takeDamage(20);
        assertEquals(GameConfig.TANK_MAX_HP - 20, tank.hp());

        // Al expirar, el escudo se limpia de la jerarquía de daño.
        world.tick(GameConfig.SHIELD_DURATION_SECONDS);
        assertNull(tank.shield(), "vencido el tiempo el escudo debe quitarse");
        assertEquals(GameConfig.TANK_MAX_HP - 20, tank.hp(),
                "el tiempo del escudo no daña al héroe");
    }

    /**
     * RF-06b: la embestida del Tanque rompe los bloques que tiene delante
     * en su camino (los atraviesa al contacto).
     */
    @Test
    void laEmbestidaRompeLosBloquesDelCamino() {
        World world = worldCon("""
                ############
                #a..+.....1#
                ############
                """);
        Tank tank = new Tank(1, "Beto", new Vec2(1.5f, 1.5f));
        world.addHero(tank, 1);

        // Sin embestida, el bloque lo detiene.
        tank.setMoveIntent(new Vec2(1f, 0f));
        world.tick(DT);
        float xSinEmbestida = tank.position().x();
        assertInstanceOf(DestructibleBlock.class, world.tileAt(4, 1),
                "sin embestida el bloque no se rompe");

        // Con embestida, el bloque del camino se rompe y lo atraviesa.
        assertTrue(world.activateAbility(1));
        for (int i = 0; i < 10; i++) {
            world.tick(DT);
        }
        assertInstanceOf(FloorTile.class, world.tileAt(4, 1),
                "la embestida debe romper el bloque de (4,1)");
        assertTrue(tank.position().x() > xSinEmbestida,
                "el tanque avanzó más con embestida: " + tank.position());
    }
}
