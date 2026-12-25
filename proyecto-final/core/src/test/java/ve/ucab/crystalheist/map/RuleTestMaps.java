package ve.ucab.crystalheist.map;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * Mapas de prueba de las reglas R1–R8 (plan 14 §9): el mapa real
 * {@code vault01} como caso que CUMPLE cada regla y variantes editadas a
 * mano (construidas sobre el texto de vault01 o sobre un arena vacía) como
 * caso que la VIOLA.
 */
final class RuleTestMaps {

    private RuleTestMaps() {
    }

    /** @return el texto de {@code vault01} tal como viaja en core. */
    static String vault01Text() throws IOException {
        try (InputStream in = RuleTestMaps.class.getResourceAsStream(MapLoader.VAULT01)) {
            if (in == null) {
                throw new IllegalStateException("no existe " + MapLoader.VAULT01);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** @return el mapa {@code vault01} cargado (cumple las 8 reglas). */
    static WorldMap vault01() throws Exception {
        return MapLoader.loadVault01();
    }

    /**
     * Copia el texto de {@code vault01}, aplica la edición sobre la matriz
     * de caracteres {@code [fila][columna]} y carga el resultado.
     */
    static WorldMap editedVault(Consumer<char[][]> edit) throws Exception {
        String[] raw = vault01Text().trim().split("\\R");
        char[][] grid = new char[raw.length][];
        for (int r = 0; r < raw.length; r++) {
            grid[r] = raw[r].toCharArray();
        }
        edit.accept(grid);
        return fromGrid(grid);
    }

    /** @return un mapa cargado desde una matriz de caracteres {@code [fila][columna]}. */
    static WorldMap fromGrid(char[][] grid) throws Exception {
        StringBuilder text = new StringBuilder();
        for (char[] row : grid) {
            text.append(row).append('\n');
        }
        return MapLoader.load(new StringReader(text.toString()));
    }

    /**
     * Arena de 31 × 19 sin muros interiores (solo piso y marcadores en las
     * posiciones del prototipo, con borde de muro). Base de mapas de prueba
     * que necesitan una geometría sencilla.
     */
    static char[][] emptyArena() {
        int width = 31;
        int height = 19;
        char[][] g = new char[height][width];
        for (int r = 0; r < height; r++) {
            for (int c = 0; c < width; c++) {
                g[r][c] = (r == 0 || r == height - 1 || c == 0 || c == width - 1) ? '#' : '.';
            }
        }
        // Zonas del prototipo (sobre el borde).
        for (int c = 14; c <= 16; c++) {
            g[0][c] = '1';
        }
        for (int r = 8; r <= 10; r++) {
            g[r][0] = '2';
            g[r][30] = '3';
        }
        // Spawns del prototipo y Núcleo.
        g[2][15] = 'a';
        g[9][2] = 'b';
        g[9][28] = 'c';
        g[9][15] = 'C';
        return g;
    }
}
