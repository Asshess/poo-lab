package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.map.FloorTile;
import ve.ucab.crystalheist.map.IndestructibleWall;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests de movimiento y colisión del {@link World} (tareas 1.2 y 1.4):
 * cada test de regla lleva su caso que la viola y el que la cumple.
 */
class WorldTest {

    /** Mapa abierto 7x6 con bordes de muro: el interior (cols 1..5, filas 1..4) es todo piso. */
    private static final String MAPA_ABIERTO = """
            #######
            #.....#
            #.....#
            #.....#
            #.....#
            #######
            """;

    /**
     * Sala 8x5 con un único spawn (P1) y sin zonas: la izquierda (col 1-2)
     * y la derecha (cols 4-6) solo se comunican por la puerta (3,2).
     */
    private static final String MAPA_UN_JUGADOR = """
            ########
            ##.#.C.#
            #.a....#
            ##.#...#
            ########
            """;

    private static final float DT = 1f / 30f;

    private World world;
    private WorldMap map;

    @BeforeEach
    void prepararMundo() throws Exception {
        map = MapLoader.load(new StringReader(MAPA_ABIERTO));
        world = new World(map, new Random(42));
        // Centro de la celda (1,1): una esquina de la retícula dejaría el
        // AABB del héroe sobre el muro de la columna 0.
        Hero hero = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(1.5f, 1.5f));
        world.addHero(hero, 1);
    }

    // Tarea 1.2: el héroe contra un muro no lo atraviesa (caso que la viola
    // sería cruzarlo) y queda pegado a la cara del muro.

    @Test
    void contraUnMuroNoLoAtraviesa() {
        world.setMoveIntent(1, new Vec2(1, 0)); // EAST
        for (int i = 0; i < 60; i++) {
            world.tick(DT);
        }
        float x = world.hero(1).position().x();
        assertEquals(6f - GameConfig.HERO_SIZE / 2f, x, 1e-4f,
                "el héroe debe quedar pegado a la cara del muro, no atravesarlo");
    }

    // Tarea 1.2: con la diagonal el eje libre sigue avanzando (deslizar junto
    // al muro, sin atarse en la esquina).

    @Test
    void enLaDiagonalElEjeLibreSigueAvanzando() {
        world.setMoveIntent(1, new Vec2(1, 0));
        for (int i = 0; i < 60; i++) {
            world.tick(DT);
        }
        float xPegado = world.hero(1).position().x();
        float yInicial = world.hero(1).position().y();
        world.setMoveIntent(1, new Vec2(1, 1)); // diagonal este-sur
        for (int i = 0; i < 30; i++) {
            world.tick(DT);
        }
        assertEquals(xPegado, world.hero(1).position().x(), 1e-4f,
                "contra el muro la X no debe seguir moviéndose");
        assertTrue(world.hero(1).position().y() > yInicial + 2f,
                "la Y debe seguir avanzando a lo largo del muro (deslizamiento)");
    }

    // Tarea 1.4: la diagonal no es más rápida que el cardinal (velocidad
    // normalizada).

    @Test
    void laDiagonalNoEsMasRapidaQueElCardinal() throws Exception {
        World mundoCardinal = new World(MapLoader.load(new StringReader(MAPA_ABIERTO)), new Random(1));
        Hero cardinal = HeroFactory.create(1, "A", HeroClass.SHOOTER, new Vec2(1.5f, 1.5f));
        mundoCardinal.addHero(cardinal, 1);
        mundoCardinal.setMoveIntent(1, new Vec2(1, 0));
        Vec2 origen = cardinal.position();
        for (int i = 0; i < 20; i++) {
            mundoCardinal.tick(DT);
        }
        float distanciaCardinal = cardinal.position().distanceTo(origen);

        World mundoDiagonal = new World(MapLoader.load(new StringReader(MAPA_ABIERTO)), new Random(1));
        Hero diagonal = HeroFactory.create(1, "B", HeroClass.SHOOTER, new Vec2(1.5f, 1.5f));
        mundoDiagonal.addHero(diagonal, 1);
        mundoDiagonal.setMoveIntent(1, new Vec2(1, 1));
        for (int i = 0; i < 20; i++) {
            mundoDiagonal.tick(DT);
        }
        float distanciaDiagonal = diagonal.position().distanceTo(origen);

        assertEquals(distanciaCardinal, distanciaDiagonal, 1e-3f,
                "con velocidad normalizada la diagonal recorre la misma distancia");
        assertEquals(4.5f * DT * 20, distanciaCardinal, 1e-3f,
                "la distancia recorrida debe ser velocidad * tiempo");
    }

    // Regla de oro 4: con la misma semilla y las mismas intenciones, dos
    // mundos reproducen la trayectoria exacta.

    @Test
    void conSemillaFijaLaTrayectoriaEsReproducible() throws Exception {
        Vec2[] patron = {
            new Vec2(1, 0), new Vec2(0, 1), new Vec2(-1, 1), new Vec2(0, -1)
        };
        Vec2[] trayectorias = new Vec2[2];
        Vec2 spawn = new Vec2(3.5f, 2.5f); // centro de la celda (3,2)
        for (int m = 0; m < 2; m++) {
            World mundo = new World(MapLoader.load(new StringReader(MAPA_ABIERTO)), new Random(42));
            Hero hero = HeroFactory.create(1, "Ana", HeroClass.SABOTEUR, spawn);
            mundo.addHero(hero, 1);
            for (int i = 0; i < 300; i++) {
                mundo.setMoveIntent(1, patron[i % 4]);
                mundo.tick(DT);
            }
            trayectorias[m] = mundo.hero(1).position();
        }
        assertNotEquals(spawn, trayectorias[0], "el héroe debió moverse");
        assertEquals(trayectorias[0], trayectorias[1],
                "con la misma semilla y las mismas intenciones la trayectoria es idéntica");
    }

    // La retícula del World es una copia: mutarla no toca el WorldMap cargado.

    @Test
    void laRetriculaDelWorldEsUnaCopiaMutable() {
        int col = 2;
        int row = 2;
        assertTrue(map.tileAt(col, row) instanceof FloorTile);
        world.placeTile(col, row, IndestructibleWall.INSTANCE);
        assertTrue(world.tileAt(col, row) instanceof IndestructibleWall,
                "placeTile debe cambiar la retícula del World");
        assertTrue(map.tileAt(col, row) instanceof FloorTile,
                "el WorldMap cargado no debe mutar con la retícula del World");
    }

    // Corrección (21/12): los mapas de prueba pueden tener menos de 3
    // spawns; la validación del muro llamaba a spawn(2) == null y caía en
    // NPE. spawnCount cuenta los spawns existentes y la validación salta
    // a los ausentes (una zona vacía no puede cortarse: true vacío).

    @Test
    void unMapaConUnSoloSpawnReportaUnSpawn() throws Exception {
        WorldMap mapa = MapLoader.load(new StringReader(MAPA_UN_JUGADOR));
        assertEquals(1, mapa.spawnCount(),
                "spawnCount debe contar los spawns existentes, no la capacidad del arreglo");
    }

    @Test
    void colocarMuroEnUnMapaDeUnJugadorNoRompeLaValidacion() throws Exception {
        World mundo = new World(
                MapLoader.load(new StringReader(MAPA_UN_JUGADOR)), new Random(42));
        assertTrue(mundo.tryPlaceArtificialWall(new Vec2(6, 1)),
                "un muro en piso libre que no corta la puerta hacia el núcleo es válido");
        assertEquals(1, mundo.countArtificialWalls());
    }

    @Test
    void unMuroQueCortaElPasoHaciaElNucleoSeRechaza() throws Exception {
        World mundo = new World(
                MapLoader.load(new StringReader(MAPA_UN_JUGADOR)), new Random(42));
        assertFalse(mundo.tryPlaceArtificialWall(new Vec2(3, 2)),
                "tapar la única puerta hacia el núcleo debe rechazar el muro");
        assertEquals(0, mundo.countArtificialWalls());
        assertTrue(mundo.tileAt(3, 2) instanceof FloorTile,
                "el muro rechazado no debe quedar en la retícula");
    }

    // F2: cuando un jugador se desconecta, su héroe duerme 30 s y luego el
    // servidor lo retira; la partida de los demás sigue corriendo.

    @Test
    void removeHeroRetiraElHeroYLaPartidaSigueCorriendo() {
        world.addHero(HeroFactory.create(2, "Beto", HeroClass.TANK, new Vec2(2.5f, 3.5f)), 2);
        world.setMoveIntent(1, new Vec2(1, 0));
        world.setMoveIntent(2, new Vec2(0, 1));
        world.removeHero(1);
        assertEquals(1, world.heroes().size(), "solo debe quedar el héroe 2");
        world.setMoveIntent(2, new Vec2(0, 1));
        float yAntes = world.hero(2).position().y();
        for (int i = 0; i < 30; i++) {
            world.tick(DT);
        }
        assertTrue(world.hero(2).position().y() > yAntes,
                "los héroes restantes deben seguir moviéndose tras el retiro");
    }

    @Test
    void removeHeroConIdInexistenteLanzaIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> world.removeHero(99),
                "retirar un héroe que no existe debe fallar, no pasar desapercibido");
        assertEquals(1, world.heroes().size(), "la lista de héroes no debe mutar");
    }

    @Test
    void unHeroRetiradoNoPuedeRecibirIntenciones() {
        world.removeHero(1);
        assertThrows(IllegalArgumentException.class, () -> world.setMoveIntent(1, new Vec2(1, 0)),
                "un héroe retirado no puede recibir intenciones");
        assertThrows(IllegalArgumentException.class, () -> world.shoot(1, new Vec2(1, 0)),
                "un héroe retirado no puede disparar");
    }
}
