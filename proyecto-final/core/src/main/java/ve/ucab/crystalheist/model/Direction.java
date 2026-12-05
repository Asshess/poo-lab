package ve.ucab.crystalheist.model;

/**
 * Las 8 direcciones de movimiento. El modo obligatorio del enunciado usa 4
 * (cardinales); las diagonales se habilitan solo con la capa FUN
 * (ver {@code docs/plan/16-mecanicas-extra.md}).
 */
public enum Direction {
    NORTH(0, -1),
    NORTH_EAST(1, -1),
    EAST(1, 0),
    SOUTH_EAST(1, 1),
    SOUTH(0, 1),
    SOUTH_WEST(-1, 1),
    WEST(-1, 0),
    NORTH_WEST(-1, -1);

    private final int dx;
    private final int dy;

    Direction(int dx, int dy) {
        this.dx = dx;
        this.dy = dy;
    }

    /** Componente X en casillas (−1, 0 o 1). */
    public int dx() {
        return dx;
    }

    /** Componente Y en casillas (−1, 0 o 1); +Y es hacia abajo en la cuadrícula. */
    public int dy() {
        return dy;
    }

    /** @return true si es una de las 4 direcciones cardinales del enunciado. */
    public boolean isCardinal() {
        return dx == 0 || dy == 0;
    }

    /** Dirección opuesta. */
    public Direction opposite() {
        return values()[(ordinal() + 4) % 8];
    }
}
