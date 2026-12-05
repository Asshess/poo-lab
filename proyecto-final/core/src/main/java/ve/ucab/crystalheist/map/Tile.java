package ve.ucab.crystalheist.map;

/**
 * Tipos de casilla del mapa. El mapa es retícula: cada celda es un tile
 * (regla de oro 6: el mapa lo genera/carga el servidor y el cliente no
 * genera mapas).
 *
 * <p>Los marcadores de posición (spawns de héroe y guardia) <b>no</b> son
 * tiles: el loader los registra como posiciones y deja la casilla como
 * {@link #FLOOR}. Las zonas de escape sí son tiles, porque el jugador puede
 * pisarlas y el render las pinta distintas.</p>
 */
public enum Tile {
    /** Muro indestructible: no se puede pisar ni romper. */
    WALL(false, false),
    /** Piso: se puede pisar. */
    FLOOR(true, false),
    /** Bloque destructible: obstáculo que se rompe al recibir daño y puede soltar bonus. */
    CRATE(false, true),
    /** Núcleo de Energía: genera cristales periódicamente. */
    CORE(true, false),
    /** Zona de Escape del jugador 1. */
    ZONE_1(true, false),
    /** Zona de Escape del jugador 2. */
    ZONE_2(true, false),
    /** Zona de Escape del jugador 3. */
    ZONE_3(true, false);

    private final boolean walkable;
    private final boolean destructible;

    Tile(boolean walkable, boolean destructible) {
        this.walkable = walkable;
        this.destructible = destructible;
    }

    /** @return true si una entidad puede ocupar esta casilla. */
    public boolean isWalkable() {
        return walkable;
    }

    /** @return true si la casilla se puede destruir (solo bloques). */
    public boolean isDestructible() {
        return destructible;
    }

    /**
     * Convierte un carácter del formato de mapa en tile.
     *
     * @return el tile, o {@code null} si el carácter no es de casilla
     *         (los marcadores de posición se resuelven aparte)
     */
    public static Tile fromChar(char c) {
        return switch (c) {
            case '#' -> WALL;
            case '.' -> FLOOR;
            case '+' -> CRATE;
            case 'C' -> CORE;
            case '1' -> ZONE_1;
            case '2' -> ZONE_2;
            case '3' -> ZONE_3;
            default -> null;
        };
    }

    /** @return true si el carácter es un tile de la retícula. */
    public static boolean isTileChar(char c) {
        return fromChar(c) != null;
    }
}
