package ve.ucab.crystalheist.guard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.map.MapGraph;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Casillas de reaparición de los guardias adicionales del escalado
 * (+1 cada {@value GameConfig#GUARD_SCALE_INTERVAL_SECONDS} s hasta
 * {@value GameConfig#GUARD_MAX_COUNT}, 01 §4.5). Los mapas traen solo dos
 * casillas de guardia ({@code 'G'}), así que los guardias extra se colocan
 * en casillas calculadas: pisables y, en distancia de grafo (BFS), lejos de
 * los spawns de los héroes, del Núcleo y de las Zonas de Escape —fix de
 * 05 §6: «spawn camping: guardia respawnea junto a un jugador → puntos de
 * reaparición lejos de zonas y de spawns».
 *
 * <p>Determinista con el {@link Random} inyectado (regla de oro 4): las
 * candidatas se barajan y se toma la primera que cumple las distancias.
 * La transitabilidad de las candidatas se consulta en la retícula
 * <b>viva</b> del {@link World} (un muro artificial sobre una candidata la
 * descarta) <b>y</b> en la generada: un bloque roto por un proyectil es
 * pisable en la viva pero sigue siendo bloque en la generada, y
 * {@link PatrolRoute#compute} valida el origen sobre la generada — ofrecer
 * una casilla rota reventaba el hilo de la sala (regresión en
 * {@code GuardSpawnerTest}, SEVERE del runbook de fase 7). Las distancias
 * son las de generación (regla R8). Un muro posterior no revalida el spawn,
 * pero la validación del muro (3.9) no deja cerrar rutas de patrulla.</p>
 */
public final class GuardSpawner {

    private GuardSpawner() {
    }

    /**
     * Busca una casilla de reaparición para un guardia adicional.
     *
     * @param world    el mundo (candidatas pisables en la retícula viva y en
     *                 la generada; distancias sobre el mapa generado)
     * @param random   generador con semilla inyectada
     * @param occupied casillas ya ocupadas por guardias (centros de casilla;
     *                 no se reaparece encima de otro guardia)
     * @return el centro de la casilla elegida, o {@code null} si el mapa no
     *         tiene ninguna candidata que cumpla las distancias (el
     *         escalado lo reintenta en el próximo intervalo)
     */
    public static Vec2 extraSpawn(World world, Random random, List<Vec2> occupied) {
        WorldMap map = world.map();
        List<Vec2> candidates = candidates(map, world, occupied);
        if (candidates.isEmpty()) {
            return null;
        }
        Collections.shuffle(candidates, random);
        int width = map.width();
        int[][] spawnDist = new int[3][];
        for (int player = 1; player <= 3; player++) {
            Vec2 spawn = map.spawn(player);
            if (spawn == null) {
                continue; // el mapa no tiene este jugador (mapas de prueba)
            }
            spawnDist[player - 1] = MapGraph.bfs(map,
                    (int) Math.floor(spawn.x()), (int) Math.floor(spawn.y()), -1, -1);
        }
        Vec2 core = map.core();
        int[] coreDist = core == null ? null
                : MapGraph.bfs(map, (int) Math.floor(core.x()),
                        (int) Math.floor(core.y()), -1, -1);
        List<Vec2> zoneCells = allZoneCells(map);
        for (Vec2 candidate : candidates) {
            int col = (int) Math.floor(candidate.x());
            int row = (int) Math.floor(candidate.y());
            int index = row * width + col;
            if (farFromSpawns(spawnDist, index)
                    && farFromCore(coreDist, index)
                    && farFromZones(zoneCells, col, row)) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * Casillas pisables en AMBAS retículas, no ocupadas por guardias: la
     * viva descarta los muros artificiales y la generada descarta las
     * casillas cuyo bloque rompió un proyectil — {@code PatrolRoute.compute}
     * valida el origen sobre la generada, y ofrecer una casilla rota
     * revienta el hilo de la sala (SEVERE del runbook de fase 7; la
     * regresión vive en {@code GuardSpawnerTest}).
     */
    private static List<Vec2> candidates(WorldMap map, World world, List<Vec2> occupied) {
        List<Vec2> candidates = new ArrayList<>();
        for (int row = 0; row < map.height(); row++) {
            for (int col = 0; col < map.width(); col++) {
                if (!world.isWalkable(col, row) || !map.isWalkable(col, row)) {
                    continue;
                }
                Vec2 center = new Vec2(col + 0.5f, row + 0.5f);
                boolean taken = false;
                for (Vec2 other : occupied) {
                    if (sameCell(other, center)) {
                        taken = true;
                        break;
                    }
                }
                if (!taken) {
                    candidates.add(center);
                }
            }
        }
        return candidates;
    }

    private static boolean farFromSpawns(int[][] spawnDist, int index) {
        for (int[] dist : spawnDist) {
            if (dist != null && dist[index] >= 0
                    && dist[index] < GameConfig.MAP_GUARD_MIN_SPAWN_DISTANCE) {
                return false;
            }
        }
        return true;
    }

    private static boolean farFromCore(int[] coreDist, int index) {
        return coreDist == null || coreDist[index] < 0
                || coreDist[index] >= GameConfig.MAP_GUARD_MIN_CORE_DISTANCE;
    }

    private static boolean farFromZones(List<Vec2> zoneCells, int col, int row) {
        for (Vec2 zone : zoneCells) {
            int zCol = (int) Math.floor(zone.x());
            int zRow = (int) Math.floor(zone.y());
            if (Math.abs(zCol - col) + Math.abs(zRow - row)
                    < GameConfig.MAP_GUARD_MIN_ZONE_DISTANCE) {
                return false;
            }
        }
        return true;
    }

    /** Todas las celdas de las tres Zonas de Escape (para la distancia). */
    private static List<Vec2> allZoneCells(WorldMap map) {
        List<Vec2> zones = new ArrayList<>();
        for (int player = 1; player <= 3; player++) {
            zones.addAll(map.zoneCells(player));
        }
        return zones;
    }

    private static boolean sameCell(Vec2 a, Vec2 b) {
        return (int) Math.floor(a.x()) == (int) Math.floor(b.x())
                && (int) Math.floor(a.y()) == (int) Math.floor(b.y());
    }
}