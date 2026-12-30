package ve.ucab.crystalheist.guard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.map.MapGraph;
import ve.ucab.crystalheist.map.MapStyle;
import ve.ucab.crystalheist.map.RuleBasedMapGenerator;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Waypoints de patrulla calculados desde el mapa generado (tarea 3.11,
 * 14 §10): «elegir 4 puntos alcanzables y ordenarlos; no hay waypoints a
 * mano». Con 100 semillas y los tres estilos, la ruta de cada casilla 'G'
 * tiene {@value GameConfig#PATROL_WAYPOINT_COUNT} waypoints pisables,
 * alcanzables desde el origen (BFS &ge; 0: el guardia no se atora) y que no
 * caen encima de un spawn ni del Núcleo (fix de 05 §6: spawn camping).
 */
class PatrolRouteTest {

    private final RuleBasedMapGenerator generator = RuleBasedMapGenerator.standard();

    /** Los tres estilos del generador (MapStyle es un record, no un enum). */
    private static final MapStyle[] ESTILOS = {
        MapStyle.LABERINTO, MapStyle.ABIERTO, MapStyle.CRUCES,
    };

    @Test
    void cienSemillasGeneranRutasDeCuatroWaypointsAlcanzables() {
        for (long seed = 0; seed < 100; seed++) {
            MapStyle style = ESTILOS[(int) (seed % ESTILOS.length)];
            WorldMap map = generator.generate(seed, style).map();
            List<Vec2> guardCells = map.guardSpawns();
            assertFalse(guardCells.isEmpty(),
                    "semilla " + seed + " " + style + ": el mapa trae casillas 'G'");
            for (Vec2 guardCell : guardCells) {
                int originCol = (int) Math.floor(guardCell.x());
                int originRow = (int) Math.floor(guardCell.y());
                Vec2 origin = new Vec2(originCol + 0.5f, originRow + 0.5f);

                PatrolRoute route = PatrolRoute.compute(map, origin, new Random(seed));
                assertEquals(GameConfig.PATROL_WAYPOINT_COUNT, route.size(),
                        "semilla " + seed + " " + style + ": la ruta tiene 4 waypoints");

                int[] reach = MapGraph.bfs(map, originCol, originRow, -1, -1);
                for (Vec2 wp : route.waypoints()) {
                    int col = (int) Math.floor(wp.x());
                    int row = (int) Math.floor(wp.y());
                    String ctx = "semilla " + seed + " " + style + " waypoint (" + col + "," + row + ")";
                    assertTrue(map.isWalkable(col, row), ctx + ": pisable");
                    assertTrue(reach[row * map.width() + col] >= 0,
                            ctx + ": alcanzable desde el origen (sin atascarse)");
                    assertFalse(isSpawnOrCore(map, col, row),
                            ctx + ": no encima de un spawn ni del Núcleo");
                }
            }
        }
    }

    /** El origen no pisable se rechaza (la ruta no puede calcularse). */
    @Test
    void elOrigenNoPisableSeRechaza() {
        WorldMap map = generator.generate(5L, MapStyle.LABERINTO).map();
        // (0,0) es muro de borde: origen inválido.
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> PatrolRoute.compute(map, new Vec2(0.5f, 0.5f), new Random(1)));
    }

    /** waypointAt aplica módulo: la ruta se recorre en ciclo. */
    @Test
    void waypointAtRecorreEnCiclo() {
        WorldMap map = generator.generate(5L, MapStyle.LABERINTO).map();
        Vec2 guardCell = map.guardSpawns().get(0);
        Vec2 origin = new Vec2((int) Math.floor(guardCell.x()) + 0.5f,
                (int) Math.floor(guardCell.y()) + 0.5f);
        PatrolRoute route = PatrolRoute.compute(map, origin, new Random(1));
        int size = route.size();
        assertEquals(route.waypoints().get(0), route.waypointAt(size),
                "el índice `size` vuelve al waypoint 0 (ciclo)");
        assertEquals(route.waypoints().get(0), route.waypointAt(0));
    }

    private static boolean isSpawnOrCore(WorldMap map, int col, int row) {
        for (int p = 1; p <= 3; p++) {
            Vec2 s = map.spawn(p);
            if (s != null && (int) Math.floor(s.x()) == col && (int) Math.floor(s.y()) == row) {
                return true;
            }
        }
        Vec2 c = map.core();
        return c != null && (int) Math.floor(c.x()) == col && (int) Math.floor(c.y()) == row;
    }
}