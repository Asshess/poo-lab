package ve.ucab.crystalheist.map;

/**
 * Plantilla fija del generador (esqueleto del plan 14 §3): borde de la
 * cuadrícula de 31 × 19, las 3 zonas de escape, el Núcleo con su anillo de
 * 4 accesos y las posiciones de spawn. Lo generado por semilla son los
 * segmentos de muro, la barrera superior, los bloques y los guardias.
 */
final class MapTemplate {

    static final int WIDTH = 31;
    static final int HEIGHT = 19;
    static final int CORE_ROW = 9;
    static final int CORE_COL = 15;
    /** Spawns de P1 (arriba), P2 (izquierda) y P3 (derecha). */
    static final int[] SPAWN_ROWS = {2, 9, 9};
    static final int[] SPAWN_COLS = {15, 2, 28};
    static final char[] SPAWN_CHARS = {'a', 'b', 'c'};
    /** Zonas de escape: pares {fila, columna}. */
    static final int[][][] ZONES = {
        {{0, 14}, {0, 15}, {0, 16}},
        {{8, 0}, {9, 0}, {10, 0}},
        {{8, 30}, {9, 30}, {10, 30}},
    };

    private MapTemplate() {
    }

    /**
     * Cuadrícula base: piso, borde de muro, zonas marcadas con {@code 1},
     * {@code 2}, {@code 3} y el anillo de accesos del Núcleo.
     */
    static char[][] baseGrid() {
        char[][] g = new char[HEIGHT][WIDTH];
        for (int r = 0; r < HEIGHT; r++) {
            for (int c = 0; c < WIDTH; c++) {
                g[r][c] = (r == 0 || r == HEIGHT - 1 || c == 0 || c == WIDTH - 1) ? '#' : '.';
            }
        }
        for (int z = 0; z < ZONES.length; z++) {
            for (int[] cell : ZONES[z]) {
                g[cell[0]][cell[1]] = (char) ('1' + z);
            }
        }
        int[][] ring = {
            {7, 11}, {7, 12}, {7, 13}, {7, 17}, {7, 18}, {7, 19},
            {11, 11}, {11, 12}, {11, 13}, {11, 17}, {11, 18}, {11, 19},
            {8, 11}, {10, 11}, {8, 19}, {10, 19},
        };
        for (int[] cell : ring) {
            g[cell[0]][cell[1]] = '#';
        }
        return g;
    }

    /** @return true si la casilla es piso del generador (ni muro ni bloque). */
    static boolean isFloor(char[][] g, int r, int c) {
        return r >= 0 && r < HEIGHT && c >= 0 && c < WIDTH
                && g[r][c] != '#' && g[r][c] != '+';
    }
}
