package ve.ucab.crystalheist.map;

import java.util.ArrayList;
import java.util.List;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Mapa del mundo en memoria: retícula de {@link Tile} + posiciones de los
 * puntos especiales (núcleo, spawns, zonas de escape, guardias).
 *
 * <p>Inmutable una vez construido por {@link MapLoader}; en F2 el
 * {@code World} trabajará sobre una copia mutable para aplicar el muro
 * artificial del Saboteador y los bloques rotos.</p>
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
    private final int crateCount;

    WorldMap(int width, int height, Tile[][] grid, Vec2 core, Vec2[] spawns,
            Vec2[][] zoneCells, List<Vec2> guardSpawns, int crateCount) {
        this.width = width;
        this.height = height;
        this.grid = grid;
        this.core = core;
        this.spawns = spawns;
        this.zoneCells = zoneCells;
        this.guardSpawns = List.copyOf(guardSpawns);
        this.crateCount = crateCount;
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
     * Spawn del jugador.
     *
     * @param player 1..3
     * @return posición del spawn
     */
    public Vec2 spawn(int player) {
        return spawns[player - 1];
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

    /** Número de bloques destructibles (para los tests de integridad). */
    public int crateCount() {
        return crateCount;
    }

    /**
     * @return true si una entidad puede ocupar la casilla
     *         (no muro ni bloque)
     */
    public boolean isWalkable(int col, int row) {
        return inBounds(col, row) && grid[row][col].isWalkable();
    }

    @Override
    public String toString() {
        return "WorldMap[" + width + "x" + height + ", bloques=" + crateCount + "]";
    }
}
