package ve.ucab.crystalheist.guard;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.map.ArtificialWall;
import ve.ucab.crystalheist.map.DestructibleBlock;
import ve.ucab.crystalheist.map.MapGraph;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.MapStyle;
import ve.ucab.crystalheist.map.RuleBasedMapGenerator;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Casillas de reaparición del escalado ({@link GuardSpawner}): pisables en la
 * retícula viva y, en distancia de grafo, lejos de spawns, del Núcleo y de
 * las Zonas de Escape (fix de 05 §6: spawn camping). Nunca se reaparece
 * encima de otro guardia ni sobre un muro artificial.
 */
class GuardSpawnerTest {

    private final RuleBasedMapGenerator generator = RuleBasedMapGenerator.standard();

    /** La casilla elegida cumple las tres distancias (R8, 14). */
    @Test
    void extraSpawnRespetaLasDistanciasDeSpawnsNucleoYZonas() {
        WorldMap map = generator.generate(7L, MapStyle.CRUCES).map();
        World world = new World(map, new Random(7));
        Vec2 spot = GuardSpawner.extraSpawn(world, new Random(7), List.of());
        assertNotNull(spot, "el mapa generado tiene candidatas válidas");

        int col = (int) Math.floor(spot.x());
        int row = (int) Math.floor(spot.y());
        int index = row * map.width() + col;
        assertTrue(world.isWalkable(col, row), "la casilla elegida es pisable");

        int[] coreDist = MapGraph.bfs(map,
                (int) Math.floor(map.core().x()), (int) Math.floor(map.core().y()), -1, -1);
        assertTrue(coreDist[index] >= GameConfig.MAP_GUARD_MIN_CORE_DISTANCE,
                "a ≥ " + GameConfig.MAP_GUARD_MIN_CORE_DISTANCE + " del Núcleo");

        for (int player = 1; player <= 3; player++) {
            Vec2 spawn = map.spawn(player);
            if (spawn == null) {
                continue;
            }
            int[] dist = MapGraph.bfs(map,
                    (int) Math.floor(spawn.x()), (int) Math.floor(spawn.y()), -1, -1);
            assertTrue(dist[index] >= GameConfig.MAP_GUARD_MIN_SPAWN_DISTANCE,
                    "a ≥ " + GameConfig.MAP_GUARD_MIN_SPAWN_DISTANCE + " del spawn " + player);
        }

        for (int player = 1; player <= 3; player++) {
            for (Vec2 zone : map.zoneCells(player)) {
                int zCol = (int) Math.floor(zone.x());
                int zRow = (int) Math.floor(zone.y());
                int manhattan = Math.abs(zCol - col) + Math.abs(zRow - row);
                assertTrue(manhattan >= GameConfig.MAP_GUARD_MIN_ZONE_DISTANCE,
                        "a ≥ " + GameConfig.MAP_GUARD_MIN_ZONE_DISTANCE + " de la zona " + player);
            }
        }
    }

    /** Nunca se reaparece encima de otro guardia (casillas ocupadas). */
    @Test
    void noReapareceEncimaDeOtroGuardia() {
        WorldMap map = generator.generate(11L, MapStyle.LABERINTO).map();
        World world = new World(map, new Random(11));
        Vec2 first = GuardSpawner.extraSpawn(world, new Random(11), List.of());
        assertNotNull(first);
        Vec2 second = GuardSpawner.extraSpawn(world, new Random(11), List.of(first));
        assertNotNull(second, "el mapa tiene más de una candidata válida");
        assertNotEquals(first, second, "la casilla ocupada no se elige de nuevo");
    }

    /** Un muro artificial sobre una candidata la descarta (retícula viva). */
    @Test
    void unMuroArtificialDescartaLaCandidata() {
        WorldMap map = generator.generate(13L, MapStyle.CRUCES).map();
        World world = new World(map, new Random(13));
        Vec2 first = GuardSpawner.extraSpawn(world, new Random(13), List.of());
        assertNotNull(first);
        world.placeTile((int) Math.floor(first.x()), (int) Math.floor(first.y()),
                ArtificialWall.INSTANCE);
        Vec2 second = GuardSpawner.extraSpawn(world, new Random(13), List.of());
        assertNotNull(second);
        assertNotEquals(first, second, "la casilla murada ya no es candidata");
    }

    /**
     * Regresión (runbook fase 7, SEVERE del hilo de la sala ZQGJ): un
     * bloque roto por un proyectil es pisable en la retícula viva del
     * {@link World} pero sigue siendo bloque en la retícula generada —
     * {@link PatrolRoute#compute} valida el origen sobre la generada y
     * revienta con {@code IllegalArgumentException}. extraSpawn no debe
     * ofrecer casillas pisables solo en la viva.
     */
    @Test
    void unBloqueDestruidoNoEsCandidataNiRevientaLaPatrulla() {
        // Semilla y estilo de la partida que revivió el bug (sala ZQGJ del
        // runbook de fase 7): (21,10) es DestructibleBlock en la generada.
        WorldMap map = generator.generate(24026702172814420L, MapStyle.LABERINTO).map();
        World world = new World(map, new Random(24026702172814420L));
        // Rompe TODOS los bloques de la retícula viva (lo que hacen los
        // proyectiles durante la partida): ninguno sigue siendo pisable en
        // la generada.
        int rotos = 0;
        for (int row = 0; row < map.height(); row++) {
            for (int col = 0; col < map.width(); col++) {
                if (map.tileAt(col, row) instanceof DestructibleBlock
                        && world.destroyBlockAt(col, row, 0)) {
                    rotos++;
                }
            }
        }
        assertTrue(rotos > 0, "el mapa tiene bloques que romper");
        for (long seed = 1; seed <= 25; seed++) {
            Vec2 spot = GuardSpawner.extraSpawn(world, new Random(seed), List.of());
            if (spot == null) {
                continue; // sin candidatas: el escalado reintenta, no es el bug
            }
            int col = (int) Math.floor(spot.x());
            int row = (int) Math.floor(spot.y());
            assertTrue(map.isWalkable(col, row),
                    "la casilla elegida con semilla " + seed + " es pisable en la "
                            + "retícula generada (un bloque roto reventaría "
                            + "PatrolRoute.compute en el hilo de la sala)");
            PatrolRoute.compute(map, spot, new Random(seed)); // no debe reventar
        }
    }

    /** Mapa donde toda casilla está a < 6 del Núcleo: no hay candidata. */
    @Test
    void sinCandidatasValidasDevuelveNull() throws Exception {
        WorldMap map = MapLoader.load(new StringReader("""
                #####
                #...#
                #.C.#
                #...#
                #####
                """));
        World world = new World(map, new Random(3));
        assertNull(GuardSpawner.extraSpawn(world, new Random(3), List.of()),
                "sin casillas a ≥ 6 del Núcleo el spawner devuelve null "
                        + "(el escalado lo reintenta en el próximo intervalo)");
    }
}