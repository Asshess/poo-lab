package ve.ucab.crystalheist.guard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import ve.ucab.crystalheist.map.MapGraph;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Ruta de patrulla de un guardia: {@value GameConfig#PATROL_WAYPOINT_COUNT}
 * waypoints <b>calculados desde el mapa generado</b> (tarea 3.11 y 14 §10:
 * «elegir 4 puntos alcanzables y ordenarlos; no hay waypoints a mano»).
 *
 * <p>El algoritmo es determinista con el {@link Random} inyectado (regla de
 * oro 4): se barren las casillas pisables candidatas (excluidos los spawns
 * de los héroes y la casilla del Núcleo, para no patrullar encima de un
 * spawn —fix de 05 §6: spawn camping—), se toman las primeras
 * {@value GameConfig#PATROL_WAYPOINT_COUNT} alcanzables desde el origen
 * (BFS de {@link MapGraph}: el mapa generado es conexo, pero la validación
 * cuesta poco y blinda contra mapas de respaldo o de prueba) y se ordenan en
 * cadena de vecino más cercano desde el origen, de modo que el recorrido
 * no dé tirones.</p>
 *
 * <p>El guardia recorre la ruta en ciclo: origen → wp0 → wp1 → wp2 → wp3
 * → origen → …, saltando de waypoint a waypoint con A*
 * ({@link PathFinder}).</p>
 */
public final class PatrolRoute {

    private final List<Vec2> waypoints;

    private PatrolRoute(List<Vec2> waypoints) {
        this.waypoints = List.copyOf(waypoints);
    }

    /**
     * Calcula la ruta de patrulla desde una casilla de origen.
     *
     * @param map    el mapa generado (retícula inmutable; los muros
     *               artificiales posteriores no invalidan la ruta —la
     *               validación del muro (3.9) evita cerrar las rutas—)
     * @param origin centro de la casilla de origen del guardia
     * @param random generador con semilla inyectada (determinismo)
     * @return la ruta con {@value GameConfig#PATROL_WAYPOINT_COUNT} waypoints
     *         (o menos si el mapa no tiene tantas candidatas alcanzables)
     * @throws IllegalArgumentException si el origen no es una casilla pisable
     */
    public static PatrolRoute compute(WorldMap map, Vec2 origin, Random random) {
        int originCol = (int) Math.floor(origin.x());
        int originRow = (int) Math.floor(origin.y());
        if (!map.isWalkable(originCol, originRow)) {
            throw new IllegalArgumentException(
                    "el origen de la patrulla (" + originCol + "," + originRow + ") no es pisable");
        }
        List<Vec2> candidates = candidates(map, originCol, originRow);
        Collections.shuffle(candidates, random);
        List<Vec2> chosen = new ArrayList<>(GameConfig.PATROL_WAYPOINT_COUNT);
        int[] reach = MapGraph.bfs(map, originCol, originRow, -1, -1);
        for (Vec2 candidate : candidates) {
            int col = (int) Math.floor(candidate.x());
            int row = (int) Math.floor(candidate.y());
            if (reach[row * map.width() + col] >= 0) {
                chosen.add(candidate);
                if (chosen.size() == GameConfig.PATROL_WAYPOINT_COUNT) {
                    break;
                }
            }
        }
        return new PatrolRoute(orderByNearestNeighbor(map, originCol, originRow, chosen));
    }

    /**
     * Casillas candidatas: pisables, no spawn de héroe y no Núcleo (un
     * waypoint encima de un spawn convertiría al guardia en campista, 05
     * §6). Las zonas de escape sí valen: patrullar junto a la zona es
     * presión legítima.
     */
    private static List<Vec2> candidates(WorldMap map, int originCol, int originRow) {
        List<Vec2> candidates = new ArrayList<>();
        for (int row = 0; row < map.height(); row++) {
            for (int col = 0; col < map.width(); col++) {
                if (!map.isWalkable(col, row)) {
                    continue;
                }
                if (col == originCol && row == originRow) {
                    continue;
                }
                if (isHeroSpawn(map, col, row) || isCore(map, col, row)) {
                    continue;
                }
                candidates.add(new Vec2(col + 0.5f, row + 0.5f));
            }
        }
        return candidates;
    }

    private static boolean isHeroSpawn(WorldMap map, int col, int row) {
        for (int player = 1; player <= 3; player++) {
            Vec2 spawn = map.spawn(player);
            if (spawn != null
                    && (int) Math.floor(spawn.x()) == col
                    && (int) Math.floor(spawn.y()) == row) {
                return true;
            }
        }
        return false;
    }

    private static boolean isCore(WorldMap map, int col, int row) {
        Vec2 core = map.core();
        return core != null
                && (int) Math.floor(core.x()) == col
                && (int) Math.floor(core.y()) == row;
    }

    /**
     * Ordena los waypoints en cadena de vecino más cercano partiendo del
     * origen (greedy determinista): así el primer tramo de la patrulla no
     * cruza el mapa de punta a punta.
     */
    private static List<Vec2> orderByNearestNeighbor(
            WorldMap map, int originCol, int originRow, List<Vec2> waypoints) {
        List<Vec2> ordered = new ArrayList<>(waypoints.size());
        List<Vec2> remaining = new ArrayList<>(waypoints);
        int col = originCol;
        int row = originRow;
        while (!remaining.isEmpty()) {
            int bestIndex = 0;
            double bestDistance = Double.MAX_VALUE;
            for (int i = 0; i < remaining.size(); i++) {
                Vec2 candidate = remaining.get(i);
                double d = Math.hypot(
                        Math.floor(candidate.x()) - col,
                        Math.floor(candidate.y()) - row);
                if (d < bestDistance) {
                    bestDistance = d;
                    bestIndex = i;
                }
            }
            Vec2 best = remaining.remove(bestIndex);
            ordered.add(best);
            col = (int) Math.floor(best.x());
            row = (int) Math.floor(best.y());
        }
        return ordered;
    }

    /** @return los waypoints en orden de recorrido (centros de casilla). */
    public List<Vec2> waypoints() {
        return waypoints;
    }

    /** @return cuántos waypoints tiene la ruta. */
    public int size() {
        return waypoints.size();
    }

    /**
     * Centro de la casilla {@code index} (módulo el tamaño de la ruta: el
     * guardia la recorre en ciclo).
     *
     * @param index índice del waypoint (se aplica módulo)
     * @return el centro de la casilla, o {@code null} si la ruta está vacía
     */
    public Vec2 waypointAt(int index) {
        if (waypoints.isEmpty()) {
            return null;
        }
        return waypoints.get(Math.floorMod(index, waypoints.size()));
    }
}