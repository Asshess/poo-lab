package ve.ucab.crystalheist.map;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Carga mapas en el formato de texto de {@code docs/plan/12} (sección 7).
 * El mapa vive en {@code core/src/main/resources/maps/} porque el servidor
 * (headless) también lo carga.
 *
 * <p>Formato: una fila por línea. Símbolos:
 * <ul>
 *   <li>{@code #} muro indestructible, {@code .} piso, {@code +} bloque destructible</li>
 *   <li>{@code B} barril explosivo (F4 M6, doc 16 §M6)</li>
 *   <li>{@code C} Núcleo de Energía, {@code 1}/{@code 2}/{@code 3} casillas de zona de escape</li>
 *   <li>{@code a}/{@code b}/{@code c} spawns de P1/P2/P3, {@code G} spawn de guardia,
 *       {@code K} cámara de seguridad (F4 M7, doc 16 §M7)</li>
 * </ul>
 * Los marcadores de posición (spawns, Núcleo y zonas) <b>no</b> son tiles:
 * su casilla queda como piso y solo se registran como coordenadas en el
 * {@link WorldMap}. Excepción: {@code K} — la cámara va montada en el muro,
 * así que su casilla queda {@link IndestructibleWall}—. El barril {@code B}
 * sí es un tile ({@link ExplosiveBarrel}).</p>
 */
public final class MapLoader {

    /** Nombre del mapa de respaldo (ver doc 12, sección 7). */
    public static final String VAULT01 = "/maps/vault01.txt";

    private MapLoader() {
    }

    /**
     * Carga y parsea un mapa desde un {@link Reader}.
     *
     * @throws MapIntegrityException si el mapa no es rectangular, tiene
     *         caracteres desconocidos o repite un marcador único
     */
    public static WorldMap load(Reader source) throws MapIntegrityException {
        List<String> lines = readLines(source);
        if (lines.isEmpty()) {
            throw new MapIntegrityException("el mapa está vacío");
        }
        int width = lines.get(0).length();
        if (width == 0) {
            throw new MapIntegrityException("el mapa tiene una fila vacía");
        }
        for (String line : lines) {
            if (line.length() != width) {
                throw new MapIntegrityException(
                        "el mapa no es rectangular: una fila mide " + line.length()
                                + " y la primera " + width);
            }
        }
        int height = lines.size();

        Tile[][] grid = new Tile[height][width];
        Vec2 core = null;
        Vec2[] spawns = new Vec2[3];
        Vec2[][] zoneCells = new Vec2[3][];
        for (int p = 0; p < 3; p++) {
            zoneCells[p] = new Vec2[0];
        }
        List<Vec2> guardSpawns = new ArrayList<>();
        List<Vec2> cameraSpawns = new ArrayList<>();
        int crateCount = 0;

        for (int row = 0; row < height; row++) {
            String line = lines.get(row);
            for (int col = 0; col < width; col++) {
                char c = line.charAt(col);
                Tile tile = Tile.fromChar(c);
                Vec2 pos = new Vec2(col, row);
                if (tile != null) {
                    grid[row][col] = tile;
                    if (tile.isDestructible()) {
                        // Bloques y barriles (F4 M6): ambos cuentan como
                        // bloques destructibles para la integridad.
                        crateCount++;
                    }
                    continue;
                }
                grid[row][col] = FloorTile.INSTANCE;
                switch (c) {
                    case 'a' -> requireMarker(spawns, 0, pos, "spawn de P1", col, row);
                    case 'b' -> requireMarker(spawns, 1, pos, "spawn de P2", col, row);
                    case 'c' -> requireMarker(spawns, 2, pos, "spawn de P3", col, row);
                    case 'C' -> {
                        if (core != null) {
                            throw new MapIntegrityException(
                                    "hay dos Núcleos de Energía en (" + col + "," + row + ")");
                        }
                        core = pos;
                    }
                    case 'G' -> guardSpawns.add(pos);
                    // Cámara de seguridad (F4 M7, doc 16 §M7): va montada en
                    // el muro, así que la casilla queda muro (a diferencia de
                    // los demás marcadores, que quedan piso).
                    case 'K' -> {
                        grid[row][col] = IndestructibleWall.INSTANCE;
                        cameraSpawns.add(pos);
                    }
                    // Las zonas registran sus casillas; su tile es piso, pero
                    // el juego y el render las tratan aparte por coordenadas.
                    case '1' -> zoneCell(zoneCells, 0, pos);
                    case '2' -> zoneCell(zoneCells, 1, pos);
                    case '3' -> zoneCell(zoneCells, 2, pos);
                    default -> throw new MapIntegrityException(
                            "carácter desconocido '" + c + "' en (" + col + "," + row + ")");
                }
            }
        }

        return new WorldMap(width, height, grid, core, spawns, zoneCells, guardSpawns,
                cameraSpawns, crateCount);
    }

    /**
     * Carga el mapa de respaldo {@code vault01} desde los recursos de core.
     *
     * @throws MapIntegrityException si el recurso no existe o el mapa es inválido
     */
    public static WorldMap loadVault01() throws MapIntegrityException {
        try (InputStream in = MapLoader.class.getResourceAsStream(VAULT01)) {
            if (in == null) {
                throw new MapIntegrityException("el recurso " + VAULT01 + " no existe en core");
            }
            return load(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
        } catch (IOException e) {
            throw new MapIntegrityException("no se pudo leer " + VAULT01 + ": " + e.getMessage(), e);
        }
    }

    private static List<String> readLines(Reader source) throws MapIntegrityException {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(source)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    lines.add(line);
                }
            }
        } catch (IOException e) {
            throw new MapIntegrityException("no se pudo leer el mapa: " + e.getMessage(), e);
        }
        return lines;
    }

    private static void requireMarker(Vec2[] markers, int idx, Vec2 pos, String name,
            int col, int row) throws MapIntegrityException {
        if (markers[idx] != null) {
            throw new MapIntegrityException("hay dos " + name + " en (" + col + "," + row + ")");
        }
        markers[idx] = pos;
    }

    private static void zoneCell(Vec2[][] zoneCells, int player, Vec2 pos) {
        Vec2[] cells = zoneCells[player];
        Vec2[] grown = new Vec2[cells.length + 1];
        System.arraycopy(cells, 0, grown, 0, cells.length);
        grown[cells.length] = pos;
        zoneCells[player] = grown;
    }
}
