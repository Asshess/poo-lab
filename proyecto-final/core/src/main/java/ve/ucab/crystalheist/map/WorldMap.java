package ve.ucab.crystalheist.map;

import java.util.ArrayList;
import java.util.List;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Mapa del mundo en memoria: retícula de {@link Tile} + posiciones de los
 * puntos especiales (núcleo, spawns, zonas de escape, guardias).
 *
 * <p>Inmutable una vez construido por {@link MapLoader}; el
 * {@code World} copia la retícula a un {@code Tile[][]} propio y mutable al
 * construirse (bloques rotos y muros del Saboteador viven en esa copia).</p>
 *
 * <p>Convención de coordenadas: x = columna (0 = izquierda), y = fila
 * (0 = arriba), en unidades de casilla.</p>
 */
public final class WorldMap {

    private final int width;
    private final int height;
    private final Tile[][] grid;
    private final Vec2 core;
    private final Vec2[] spawns;
    private final Vec2[][] zoneCells;
    private final List<Vec2> guardSpawns;
    /**
     * Casillas de muro con cámara de seguridad (F4 M7, doc 16 §M7): el
     * marcador {@code 'K'} del formato de mapa. Su casilla <b>queda muro</b>
     * (la cámara va montada en él), a diferencia de los demás marcadores,
     * que quedan piso.
     */
    private final List<Vec2> cameraSpawns;
    private final int crateCount;

    WorldMap(int width, int height, Tile[][] grid, Vec2 core, Vec2[] spawns,
            Vec2[][] zoneCells, List<Vec2> guardSpawns, List<Vec2> cameraSpawns,
            int crateCount) {
        this.width = width;
        this.height = height;
        this.grid = grid;
        this.core = core;
        this.spawns = spawns;
        this.zoneCells = zoneCells;
        this.guardSpawns = List.copyOf(guardSpawns);
        this.cameraSpawns = List.copyOf(cameraSpawns);
        this.crateCount = crateCount;
    }

    /**
     * @return una copia de la retícula de tiles (copia por filas; los
     *         {@code Tile} son objetos de valor inmutables, ver
     *         {@link DestructibleBlock#onHit}). El {@code World} la usa
     *         como base de su retícula mutable; nadie más debe conservarla.
     */
    public Tile[][] grid() {
        Tile[][] copy = new Tile[grid.length][];
        for (int row = 0; row < grid.length; row++) {
            copy[row] = grid[row].clone();
        }
        return copy;
    }

    /** Ancho en casillas. */
    public int width() {
        return width;
    }

    /** Alto en casillas. */
    public int height() {
        return height;
    }

    /** @return true si la columna/fila está dentro de la retícula. */
    public boolean inBounds(int col, int row) {
        return col >= 0 && col < width && row >= 0 && row < height;
    }

    /**
     * @param col columna
     * @param row fila
     * @return el tile de la casilla
     * @throws IndexOutOfBoundsException si está fuera de la retícula
     */
    public Tile tileAt(int col, int row) {
        return grid[row][col];
    }

    /** Posición del Núcleo de Energía (la validación garantiza que existe). */
    public Vec2 core() {
        return core;
    }

    /**
     * Celda del spawn del jugador (índice de columna y fila).
     *
     * @param player 1..3
     * @return la celda del spawn
     */
    public Vec2 spawn(int player) {
        return spawns[player - 1];
    }

    /**
     * Posición de aparición del héroe: el centro de la celda del spawn. Los
     * personajes se modelan con coordenadas continuas y su AABB debe quedar
     * dentro de su celda, no en la esquina de la retícula.
     *
     * @param player 1..3
     * @return el centro de la celda del spawn
     */
    public Vec2 spawnCenter(int player) {
        return spawns[player - 1].plus(new Vec2(0.5f, 0.5f));
    }

    /**
     * Casillas de la Zona de Escape de un jugador.
     *
     * @param player 1..3
     * @return lista de casillas de la zona
     */
    public List<Vec2> zoneCells(int player) {
        return List.of(zoneCells[player - 1]);
    }

    /** Posiciones iniciales de los guardias. */
    public List<Vec2> guardSpawns() {
        return guardSpawns;
    }

    /**
     * Casillas de muro con cámara de seguridad (F4 M7, doc 16 §M7); vacía
     * en los mapas sin cámaras (vault01 y los mapas anteriores a F4).
     */
    public List<Vec2> cameraSpawns() {
        return cameraSpawns;
    }

    /** Número de bloques destructibles (para los tests de integridad). */
    public int crateCount() {
        return crateCount;
    }

    /**
     * @return cuántos spawns tiene el mapa (los mapas de la partida tienen
     *         3; un mapa de prueba puede tener menos)
     */
    public int spawnCount() {
        int count = 0;
        for (Vec2 spawn : spawns) {
            if (spawn != null) {
                count++;
            }
        }
        return count;
    }

    /**
     * @return true si una entidad puede ocupar la casilla
     *         (no muro ni bloque)
     */
    public boolean isWalkable(int col, int row) {
        return inBounds(col, row) && grid[row][col].isWalkable();
    }

    /** @return resumen legible: dimensiones y número de bloques. */
    @Override
    public String toString() {
        return "WorldMap[" + width + "x" + height + ", bloques=" + crateCount + "]";
    }
}
