package ve.ucab.crystalheist.map;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Recorridos sobre la retícula de un {@link WorldMap} para las reglas de
 * validación: BFS de distancias y camino más corto, con arreglos primitivos
 * (sin {@code HashMap} y en orden fijo, regla 4 de {@code AGENTS.md}).
 *
 * <p>Los bloques destructibles cuentan como pared: solo se pisa una casilla
 * si {@link WorldMap#isWalkable} es cierto.</p>
 *
 * <p>Pública desde la fase 3 de F3: {@code PatrolRoute} y
 * {@code GuardSpawner} (paquete {@code guard}) usan {@link #bfs} para
 * validar alcanzabilidad de waypoints y distancias de reaparición.</p>
 */
public final class MapGraph {

    /** Orden fijo de vecinos (sur, norte, este, oeste), como el prototipo. */
    private static final int[][] N4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private MapGraph() {
    }

    /**
     * BFS de distancias (en pasos) desde una casilla, opcionalmente sin
     * poder pisar otra casilla (para la prueba de cuello de botella).
     *
     * <p>Pública desde la fase 3 de F3: {@code PatrolRoute} y
     * {@code GuardSpawner} (paquete {@code guard}) la usan para validar
     * alcanzabilidad de waypoints y distancias de reaparición.</p>
     *
     * @return arreglo {@code row * width + col} con la distancia, o {@code -1}
     *         si no se alcanza (o si la casilla de origen no es pisable)
     */
    public static int[] bfs(WorldMap map, int srcCol, int srcRow, int bannedCol, int bannedRow) {
        int w = map.width();
        int h = map.height();
        int[] dist = new int[w * h];
        Arrays.fill(dist, -1);
        if (!map.isWalkable(srcCol, srcRow)) {
            return dist;
        }
        int[] queue = new int[w * h];
        int head = 0;
        int tail = 0;
        int src = srcRow * w + srcCol;
        dist[src] = 0;
        queue[tail++] = src;
        while (head < tail) {
            int cur = queue[head++];
            int col = cur % w;
            int row = cur / w;
            int nextDist = dist[cur] + 1;
            for (int[] d : N4) {
                int nc = col + d[1];
                int nr = row + d[0];
                if (!map.isWalkable(nc, nr)) {
                    continue;
                }
                if (nc == bannedCol && nr == bannedRow) {
                    continue;
                }
                int idx = nr * w + nc;
                if (dist[idx] < 0) {
                    dist[idx] = nextDist;
                    queue[tail++] = idx;
                }
            }
        }
        return dist;
    }

    /**
     * Camino más corto desde una casilla hasta cualquiera de las casillas
     * objetivo (BFS con predecesores).
     *
     * @param goals arreglo {@code row * width + col} con true en los destinos
     * @return lista de casillas {@code [col, row]} desde el origen hasta el
     *         destino (ambos incluidos), o {@code null} si no hay camino
     */
    static List<int[]> shortestPath(WorldMap map, int srcCol, int srcRow, boolean[] goals) {
        int w = map.width();
        int h = map.height();
        if (!map.isWalkable(srcCol, srcRow)) {
            return null;
        }
        int[] prev = new int[w * h];
        Arrays.fill(prev, -2);
        int[] queue = new int[w * h];
        int head = 0;
        int tail = 0;
        int src = srcRow * w + srcCol;
        prev[src] = -1;
        queue[tail++] = src;
        int found = -1;
        while (head < tail) {
            int cur = queue[head++];
            if (goals[cur]) {
                found = cur;
                break;
            }
            int col = cur % w;
            int row = cur / w;
            for (int[] d : N4) {
                int nc = col + d[1];
                int nr = row + d[0];
                if (!map.isWalkable(nc, nr)) {
                    continue;
                }
                int idx = nr * w + nc;
                if (prev[idx] == -2) {
                    prev[idx] = cur;
                    queue[tail++] = idx;
                }
            }
        }
        if (found < 0) {
            return null;
        }
        List<int[]> path = new ArrayList<>();
        for (int cur = found; cur != -1; cur = prev[cur]) {
            path.add(0, new int[]{cur % w, cur / w});
        }
        return path;
    }

    /** @return índice {@code row * width + col} de una casilla. */
    static int index(WorldMap map, Vec2 cell) {
        return Math.round(cell.y()) * map.width() + Math.round(cell.x());
    }

    /** @return índice {@code row * width + col} de una casilla. */
    static int index(WorldMap map, int col, int row) {
        return row * map.width() + col;
    }

    /** @return true si la casilla está dentro de la retícula. */
    static boolean inBounds(WorldMap map, int col, int row) {
        return map.inBounds(col, row);
    }
}
