package ve.ucab.crystalheist.client;

import ve.ucab.crystalheist.map.Tile;
import ve.ucab.crystalheist.model.Rect;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.net.MatchStart;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Retícula de colisión local del cliente: reconstruye los tiles desde la
 * cuadrícula del {@link MatchStart} (el mapa lo genera el servidor, regla 6
 * de {@code AGENTS.md}) y reproduce la colisión por eje del
 * {@link ve.ucab.crystalheist.World} para la <b>predicción del héroe
 * local</b> (plan 04 §5): misma {@code HERO_SIZE}, mismo EPS, misma
 * resolución X→Y, para que la predicción no diverja del servidor.
 *
 * <p>Los bloques destructibles se actualizan con los
 * {@link ve.ucab.crystalheist.net.GameEventMsg} de red (bloque roto → piso),
 * de modo que la predicción siga siendo válida durante la partida.</p>
 */
public final class CollisionGrid {

    /** Mismo margen que el {@code World} (evita que el borde exacto cuente). */
    private static final float EPS = 1e-4f;

    private final int cols;
    private final int rows;
    private final Tile[][] grid; // [fila][columna]

    /**
     * @param cols columnas de la cuadrícula
     * @param rows filas de la cuadrícula
     * @param grid retícula [fila][columna] (se copia: la retícula es la
     *             propietaria de sus tiles y la muta con {@link #setTile})
     */
    public CollisionGrid(int cols, int rows, Tile[][] grid) {
        this.cols = cols;
        this.rows = rows;
        Tile[][] copia = new Tile[rows][];
        for (int row = 0; row < rows; row++) {
            copia[row] = grid[row].clone();
        }
        this.grid = copia;
    }

    /**
     * Reconstruye la retícula desde un {@link MatchStart} (byte a byte,
     * fila a fila).
     *
     * @throws IllegalArgumentException si un código de tile no existe
     */
    public static CollisionGrid fromMatchStart(MatchStart matchStart) {
        int cols = matchStart.cols();
        int rows = matchStart.rows();
        Tile[][] grid = new Tile[rows][cols];
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                grid[row][col] = Tile.fromCode(matchStart.grid()[row * cols + col]);
            }
        }
        return new CollisionGrid(cols, rows, grid);
    }

    /** @return columnas de la retícula. */
    public int cols() {
        return cols;
    }

    /** @return filas de la retícula. */
    public int rows() {
        return rows;
    }

    /** @return true si la casilla existe y es pisable (mismo criterio que el servidor). */
    public boolean isWalkable(int col, int row) {
        return row >= 0 && row < rows && col >= 0 && col < cols && grid[row][col].isWalkable();
    }

    /** @return el tile de la casilla (o {@code null} si no existe). */
    public Tile tileAt(int col, int row) {
        if (!isInBounds(col, row)) {
            return null;
        }
        return grid[row][col];
    }

    /** Cambia una casilla (bloques rotos por {@code GameEventMsg}). */
    public void setTile(int col, int row, Tile tile) {
        if (isInBounds(col, row)) {
            grid[row][col] = tile;
        }
    }

    private boolean isInBounds(int col, int row) {
        return col >= 0 && col < cols && row >= 0 && row < rows;
    }

    /**
     * Mueve una entidad desde ({@code x}, {@code y}) aplicando {@code delta}
     * con colisión AABB resuelta por eje (primero X, luego Y), espejo
     * exacto de {@code World.resolveMovement} (tarea 1.2).
     *
     * @param x posición X actual (centro de la entidad, en casillas)
     * @param y posición Y actual (centro, en casillas)
     * @param delta desplazamiento pedido en este paso
     * @return la posición final efectiva
     */
    public Vec2 resolveMovement(float x, float y, Vec2 delta) {
        float size = GameConfig.HERO_SIZE;
        if (delta.x() != 0f) {
            Rect probe = rectCentrado(x + delta.x(), y, size);
            if (!collides(probe)) {
                x += delta.x();
            } else {
                ProbeRange range = probeRange(probe);
                x = delta.x() > 0
                        ? range.minBlockingCol() - size / 2f
                        : range.maxBlockingCol() + 1f + size / 2f;
            }
        }
        if (delta.y() != 0f) {
            Rect probe = rectCentrado(x, y + delta.y(), size);
            if (!collides(probe)) {
                y += delta.y();
            } else {
                ProbeRange range = probeRange(probe);
                y = delta.y() > 0
                        ? range.minBlockingRow() - size / 2f
                        : range.maxBlockingRow() + 1f + size / 2f;
            }
        }
        return new Vec2(x, y);
    }

    private static Rect rectCentrado(float cx, float cy, float size) {
        return new Rect(cx - size / 2f, cy - size / 2f, size, size);
    }

    private boolean collides(Rect area) {
        ProbeRange range = probeRange(area);
        for (int row = range.minRow(); row <= range.maxRow(); row++) {
            for (int col = range.minCol(); col <= range.maxCol(); col++) {
                if (!isWalkable(col, row)) {
                    return true;
                }
            }
        }
        return false;
    }

    private ProbeRange probeRange(Rect area) {
        int minCol = (int) Math.floor(area.x() + EPS);
        int maxCol = (int) Math.floor(area.x() + area.width() - EPS);
        int minRow = (int) Math.floor(area.y() + EPS);
        int maxRow = (int) Math.floor(area.y() + area.height() - EPS);
        int minBlockingCol = Integer.MAX_VALUE;
        int maxBlockingCol = Integer.MIN_VALUE;
        int minBlockingRow = Integer.MAX_VALUE;
        int maxBlockingRow = Integer.MIN_VALUE;
        for (int row = minRow; row <= maxRow; row++) {
            for (int col = minCol; col <= maxCol; col++) {
                if (!isWalkable(col, row)) {
                    minBlockingCol = Math.min(minBlockingCol, col);
                    maxBlockingCol = Math.max(maxBlockingCol, col);
                    minBlockingRow = Math.min(minBlockingRow, row);
                    maxBlockingRow = Math.max(maxBlockingRow, row);
                }
            }
        }
        return new ProbeRange(minCol, maxCol, minRow, maxRow,
                minBlockingCol, maxBlockingCol, minBlockingRow, maxBlockingRow);
    }

    /** Rango de casillas sonda + caras de los tiles que bloquean. */
    private record ProbeRange(int minCol, int maxCol, int minRow, int maxRow,
            int minBlockingCol, int maxBlockingCol, int minBlockingRow, int maxBlockingRow) {
    }
}
