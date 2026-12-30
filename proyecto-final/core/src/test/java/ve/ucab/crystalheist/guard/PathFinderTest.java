package ve.ucab.crystalheist.guard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.map.ArtificialWall;
import ve.ucab.crystalheist.map.DestructibleBlock;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests mínimos de {@link PathFinder} (05 §4): camino recto, rodea muro,
 * sin camino → vacío, no pasa bloques y cambia de ruta con un muro
 * artificial. Cada regla lleva su caso que la viola y el que la cumple.
 */
class PathFinderTest {

    /** Mapa abierto 9x6: el interior (cols 1..7, filas 1..4) es todo piso. */
    private static final String MAPA = """
            #########
            #.......#
            #.......#
            #.......#
            #.......#
            #########
            """;

    private World world;
    private WorldMap map;
    private PathFinder finder;

    @BeforeEach
    void preparar() throws Exception {
        map = MapLoader.load(new StringReader(MAPA));
        world = new World(map, new Random(42));
        finder = new PathFinder(map);
    }

    /** La casilla (centro) de la ruta se expresa como {@code col + 0.5, row + 0.5}. */
    private static boolean pasaPor(List<Vec2> path, int col, int row) {
        for (Vec2 p : path) {
            if ((int) Math.floor(p.x()) == col && (int) Math.floor(p.y()) == row) {
                return true;
            }
        }
        return false;
    }

    /** Camino recto sin obstáculos: longitud = distancia Manhattan. */
    @Test
    void caminoRectoSinObstaculosTieneLongitudEsperada() {
        // (1,1) -> (7,4): Manhattan = 6 + 3 = 9 pasos.
        List<Vec2> path = finder.findPath(world, 1, 1, 7, 4);
        assertEquals(9, path.size(), "la ruta óptima tiene 9 casillas");
        Vec2 last = path.get(path.size() - 1);
        assertEquals(7.5f, last.x(), 1e-4f, "la ruta termina en el centro de la meta");
        assertEquals(4.5f, last.y(), 1e-4f);
    }

    /** Rodea un muro: la ruta óptima no lo pisa y cuesta 2 pasos más. */
    @Test
    void rodeaUnMuro() {
        world.placeTile(4, 2, ArtificialWall.INSTANCE);
        // (1,2) -> (7,2): directo serían 6; el muro en (4,2) fuerza un
        // desvío por la fila 1 o la 3 = 8 casillas.
        List<Vec2> path = finder.findPath(world, 1, 2, 7, 2);
        assertEquals(8, path.size(), "el desvío alrededor del muro cuesta 8");
        assertFalse(pasaPor(path, 4, 2), "la ruta no puede pisar el muro");
    }

    /** Sin camino (muro que sella la columna): devuelve lista vacía. */
    @Test
    void devuelveVacioSiNoHayCamino() {
        // Sellamos la columna 4 por completo: (1,2) no llega a (7,2).
        for (int row = 1; row <= 4; row++) {
            world.placeTile(4, row, ArtificialWall.INSTANCE);
        }
        List<Vec2> path = finder.findPath(world, 1, 2, 7, 2);
        assertTrue(path.isEmpty(), "sin camino debe devolver la lista vacía");
    }

    /** Los bloques destructibles cuentan como muro: la ruta los rodea. */
    @Test
    void noPasaPorBloquesDestructibles() {
        world.placeTile(4, 2, new DestructibleBlock(GameConfig.CRATE_HP));
        List<Vec2> path = finder.findPath(world, 1, 2, 7, 2);
        assertEquals(8, path.size(), "el bloque fuerza el mismo desvío que un muro");
        assertFalse(pasaPor(path, 4, 2), "la ruta no atraviesa el bloque");
    }

    /** Cambia de ruta al agregar un muro artificial sobre el camino óptimo. */
    @Test
    void cambiaDeRutaSiSeAgregaUnMuroArtificial() {
        List<Vec2> antes = finder.findPath(world, 1, 2, 7, 2);
        assertEquals(6, antes.size(), "sin muro la ruta recta tiene 6 casillas");
        assertTrue(pasaPor(antes, 4, 2), "la ruta recta pasa por (4,2)");

        world.placeTile(4, 2, ArtificialWall.INSTANCE);
        List<Vec2> despues = finder.findPath(world, 1, 2, 7, 2);
        assertEquals(8, despues.size(), "con el muro la ruta se alarga a 8");
        assertFalse(pasaPor(despues, 4, 2), "la nueva ruta evita el muro artificial");
    }

    /** Origen = destino: no hay casillas que recorrer. */
    @Test
    void origenIgualDestinoDevuelveVacio() {
        assertTrue(finder.findPath(world, 3, 2, 3, 2).isEmpty());
    }

    /** isConnected: misma casilla pisable → conectada; sellada → no. */
    @Test
    void isConnectedRespondeConectividad() {
        assertTrue(finder.isConnected(world, 3, 2, 3, 2), "la misma casilla está conectada");
        assertTrue(finder.isConnected(world, 1, 2, 7, 2), "el mapa abierto está conectado");
        for (int row = 1; row <= 4; row++) {
            world.placeTile(4, row, ArtificialWall.INSTANCE);
        }
        assertFalse(finder.isConnected(world, 1, 2, 7, 2), "la columna sellada corta la conexión");
    }
}