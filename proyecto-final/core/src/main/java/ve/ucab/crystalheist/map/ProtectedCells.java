package ve.ucab.crystalheist.map;

import java.util.List;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Celdas protegidas de un mapa (plan 14 §4 y prototipo): zonas que el
 * generador nunca modifica (salvo el esqueleto fijo) y que la regla R5
 * (cuellos de botella) no considera.
 *
 * <p>Se derivan de los marcadores del propio mapa:</p>
 * <ul>
 *   <li>alrededor del Núcleo: filas {@code core.row ± 3}, columnas {@code core.col ± 5}</li>
 *   <li>radio 1 (3 × 3) alrededor de cada spawn</li>
 *   <li>frente de cada zona de escape: 2 filas/columnas hacia el interior desde la zona</li>
 * </ul>
 * <p>Para el mapa estándar de 31 × 19 con los marcadores del prototipo el
 * resultado coincide exactamente con {@code protected_cells()} de
 * {@code mapgen_prototype.py}.</p>
 */
final class ProtectedCells {

    private ProtectedCells() {
    }

    /**
     * Celdas protegidas de la plantilla estándar del generador (31 × 19).
     *
     * @return matriz {@code [row][col]} con true en las celdas protegidas
     */
    static boolean[][] forTemplate() {
        Vec2 core = new Vec2(MapTemplate.CORE_COL, MapTemplate.CORE_ROW);
        Vec2[] spawns = new Vec2[MapTemplate.SPAWN_ROWS.length];
        for (int i = 0; i < spawns.length; i++) {
            spawns[i] = new Vec2(MapTemplate.SPAWN_COLS[i], MapTemplate.SPAWN_ROWS[i]);
        }
        @SuppressWarnings("unchecked")
        List<Vec2>[] zones = new List[MapTemplate.ZONES.length];
        for (int z = 0; z < zones.length; z++) {
            List<Vec2> cells = new java.util.ArrayList<>();
            for (int[] cell : MapTemplate.ZONES[z]) {
                cells.add(new Vec2(cell[1], cell[0]));
            }
            zones[z] = cells;
        }
        return build(MapTemplate.WIDTH, MapTemplate.HEIGHT, core, spawns, zones);
    }

    /**
     * Celdas protegidas derivadas de los marcadores de un mapa.
     *
     * @param map mapa ya cargado
     * @return matriz {@code [row][col]} con true en las celdas protegidas
     */
    static boolean[][] forMap(WorldMap map) {
        Vec2[] spawns = new Vec2[3];
        @SuppressWarnings("unchecked")
        List<Vec2>[] zones = new List[3];
        for (int p = 0; p < 3; p++) {
            spawns[p] = map.spawn(p + 1);
            zones[p] = map.zoneCells(p + 1);
        }
        return build(map.width(), map.height(), map.core(), spawns, zones);
    }

    private static boolean[][] build(int width, int height, Vec2 core,
            Vec2[] spawns, List<Vec2>[] zones) {
        boolean[][] prot = new boolean[height][width];
        if (core != null) {
            int coreCol = Math.round(core.x());
            int coreRow = Math.round(core.y());
            markRect(prot, coreRow - 3, coreRow + 3, coreCol - 5, coreCol + 5);
        }
        for (Vec2 spawn : spawns) {
            if (spawn == null) {
                continue;
            }
            int col = Math.round(spawn.x());
            int row = Math.round(spawn.y());
            markRect(prot, row - 1, row + 1, col - 1, col + 1);
        }
        for (List<Vec2> zone : zones) {
            if (zone == null || zone.isEmpty()) {
                continue;
            }
            int minRow = Integer.MAX_VALUE;
            int maxRow = Integer.MIN_VALUE;
            int minCol = Integer.MAX_VALUE;
            int maxCol = Integer.MIN_VALUE;
            for (Vec2 cell : zone) {
                int col = Math.round(cell.x());
                int row = Math.round(cell.y());
                minRow = Math.min(minRow, row);
                maxRow = Math.max(maxRow, row);
                minCol = Math.min(minCol, col);
                maxCol = Math.max(maxCol, col);
            }
            if (minRow == 0) {
                markRect(prot, 1, 2, minCol - 1, maxCol + 1);
            } else if (minCol == 0) {
                markRect(prot, minRow - 1, maxRow + 1, 1, 2);
            } else if (maxCol == width - 1) {
                markRect(prot, minRow - 1, maxRow + 1, width - 3, width - 2);
            }
        }
        return prot;
    }

    private static void markRect(boolean[][] prot, int r0, int r1, int c0, int c1) {
        int height = prot.length;
        int width = prot[0].length;
        for (int r = Math.max(0, r0); r <= Math.min(height - 1, r1); r++) {
            for (int c = Math.max(0, c0); c <= Math.min(width - 1, c1); c++) {
                prot[r][c] = true;
            }
        }
    }
}
