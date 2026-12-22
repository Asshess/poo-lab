package ve.ucab.crystalheist.net;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Inicio de la partida: el servidor manda la cuadrícula completa del mapa
 * (plan 14 §7: el mapa lo genera el servidor, el cliente no genera mapas).
 *
 * <p>La cuadrícula viaja byte a byte: un byte por casilla con el código de
 * su subtipo de tile ({@code Tile.code()}); en F2–3 se usa
 * {@code vault01} vía {@code MapLoader} y desde la fase 4 el generador
 * procedural. Los marcadores (spawns, Núcleo, zonas) no son tiles: viajan
 * aparte como celdas.</p>
 *
 * @param seed semilla de la partida (mostrada en el lobby)
 * @param mapStyle estilo con el que se generó el mapa
 * @param cols columnas de la cuadrícula
 * @param rows filas de la cuadrícula
 * @param grid cuadrícula de {@code cols * rows} bytes (orden: fila a fila)
 * @param core celda del Núcleo de Energía
 * @param spawns celdas de aparición, por jugador (3)
 * @param zonas celdas de la Zona de Escape, por jugador (3 listas)
 * @param hostId id del anfitrión
 */
public record MatchStart(long seed, MapStyle mapStyle, int cols, int rows, byte[] grid,
                          Cell core, List<Cell> spawns, List<List<Cell>> zonas, int hostId)
        implements Message {

    public MatchStart {
        if (cols <= 0 || rows <= 0) {
            throw new IllegalArgumentException("dimensiones inválidas: " + cols + "x" + rows);
        }
        if (grid == null || grid.length != cols * rows) {
            throw new IllegalArgumentException("la cuadrícula debe tener "
                    + cols * rows + " bytes, tiene " + (grid == null ? -1 : grid.length));
        }
        grid = grid.clone();
        core = Objects.requireNonNull(core, "core");
        spawns = List.copyOf(spawns);
        zonas = zonas.stream().map(List::copyOf).toList();
    }

    /**
     * La igualdad generada por el record compara {@code grid} por referencia;
     * aquí se compara contenido, como corresponde a una cuadrícula.
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof MatchStart o)) {
            return false;
        }
        return seed == o.seed && mapStyle == o.mapStyle && cols == o.cols && rows == o.rows
                && Arrays.equals(grid, o.grid) && core.equals(o.core)
                && spawns.equals(o.spawns) && zonas.equals(o.zonas) && hostId == o.hostId;
    }

    @Override
    public int hashCode() {
        return Objects.hash(seed, mapStyle, cols, rows,
                Arrays.hashCode(grid), core, spawns, zonas, hostId);
    }

    @Override
    public MessageType type() {
        return MessageType.MATCH_START;
    }

    /**
     * Celda de la cuadrícula (columna, fila).
     *
     * @param col columna (0..cols−1)
     * @param row fila (0..rows−1)
     */
    public record Cell(int col, int row) {
    }
}
