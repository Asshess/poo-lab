package ve.ucab.crystalheist.map;

import java.util.Optional;

/**
 * R7 — Sin callejones (plan 14 §6): ninguna casilla libre con un solo
 * vecino libre fuera de lo protegido. Evita rincones donde se atascan
 * guardias y jugadores.
 */
public final class NoDeadEndRule implements MapRule {

    private static final int[][] N4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** @return identificador corto de la regla: {@code "R7"}. */
    @Override
    public String id() {
        return "R7";
    }

    /**
     * Verifica que no haya casillas libres con un solo vecino libre fuera de lo
     * protegido: evita rincones donde se atascan guardias y jugadores.
     *
     * @param map mapa candidato
     * @return la violación con el primer callejón, o vacío si la cumple
     */
    @Override
    public Optional<Violation> check(WorldMap map) {
        boolean[][] prot = ProtectedCells.forMap(map);
        int deadEnds = 0;
        int firstCol = -1;
        int firstRow = -1;
        for (int row = 1; row < map.height() - 1; row++) {
            for (int col = 1; col < map.width() - 1; col++) {
                if (prot[row][col] || !map.isWalkable(col, row)) {
                    continue;
                }
                int freeNeighbors = 0;
                for (int[] d : N4) {
                    if (map.isWalkable(col + d[1], row + d[0])) {
                        freeNeighbors++;
                    }
                }
                if (freeNeighbors <= 1) {
                    if (deadEnds == 0) {
                        firstCol = col;
                        firstRow = row;
                    }
                    deadEnds++;
                }
            }
        }
        if (deadEnds > 0) {
            return Optional.of(new Violation(id(), "callejón en (" + firstCol + ","
                    + firstRow + ")" + (deadEnds > 1 ? " y " + (deadEnds - 1) + " más" : "")));
        }
        return Optional.empty();
    }
}
