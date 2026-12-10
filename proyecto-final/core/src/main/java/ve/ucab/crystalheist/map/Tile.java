package ve.ucab.crystalheist.map;

import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Concepto de casilla de la retícula (doc 02, sección 3): se modela y no se
 * instancia. Los subtipos son objetos de valor inmutables:
 * <ul>
 *   <li>{@link FloorTile} piso, pisible</li>
 *   <li>{@link IndestructibleWall} muro fijo del mapa</li>
 *   <li>{@link DestructibleBlock} bloque rompible (lleva su propio HP)</li>
 *   <li>{@link ArtificialWall} muro colocado por el Saboteador</li>
 * </ul>
 *
 * <p>El Núcleo de Energía y las Zonas de Escape <b>no</b> son tiles: el
 * loader los registra como posiciones en {@link WorldMap} y deja su casilla
 * como piso (misma convención que los marcadores de spawn).</p>
 */
public interface Tile {

    /** @return true si una entidad puede ocupar esta casilla. */
    boolean isWalkable();

    /** @return true si la casilla se puede destruir (solo bloques). */
    boolean isDestructible();

    /**
     * Estado siguiente de la casilla tras recibir un impacto de
     * {@code damage} puntos. Los indestructibles devuelven {@code this};
     * un bloque dañado devuelve una copia con HP reducido, y si el daño lo
     * destruye devuelve el piso que queda en su lugar.
     *
     * @param damage puntos de daño recibidos (&ge; 0)
     * @return el tile resultante (nunca {@code null})
     */
    Tile onHit(int damage);

    /**
     * Convierte un carácter del formato de mapa (doc 12, sección 7) en tile.
     *
     * @return el tile, o {@code null} si el carácter es un marcador de
     *         posición (spawns, Núcleo, zonas) o no es de casilla
     */
    static Tile fromChar(char c) {
        return switch (c) {
            case '#' -> IndestructibleWall.INSTANCE;
            case '.' -> FloorTile.INSTANCE;
            case '+' -> new DestructibleBlock(GameConfig.CRATE_HP);
            default -> null;
        };
    }
}
