package ve.ucab.crystalheist.map;

import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Concepto de casilla de la retícula (doc 02, sección 3): se modela y no se
 * instancia. Los subtipos son objetos de valor inmutables:
 * <ul>
 *   <li>{@link FloorTile} piso, pisible</li>
 *   <li>{@link IndestructibleWall} muro fijo del mapa</li>
 *   <li>{@link DestructibleBlock} bloque rompible (lleva su propio HP)</li>
 *   <li>{@link ExplosiveBarrel} barril explosivo (F4 M6: detona al romperse)</li>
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
     * Código de protocolo de este subtipo de casilla (doc 04 §4: la
     * cuadrícula viaja en {@code MatchStart} un byte por casilla).
     *
     * @return 0 piso, 1 muro fijo, 2 bloque destructible, 3 muro artificial,
     *         4 barril explosivo (F4 M6, V9)
     */
    byte code();

    /**
     * Reconstruye un tile desde su código de protocolo (lo usa el cliente al
     * recibir {@code MatchStart}); el bloque sale con su HP completo.
     *
     * @param code código recibido en la cuadrícula
     * @return el tile correspondiente
     * @throws IllegalArgumentException si el código no existe
     */
    static Tile fromCode(byte code) {
        return switch (code) {
            case 0 -> FloorTile.INSTANCE;
            case 1 -> IndestructibleWall.INSTANCE;
            case 2 -> new DestructibleBlock(GameConfig.CRATE_HP);
            case 3 -> ArtificialWall.INSTANCE;
            case 4 -> new ExplosiveBarrel(GameConfig.BARREL_HP);
            default -> throw new IllegalArgumentException("código de tile inválido: " + code);
        };
    }

    /**
     * Convierte un carácter del formato de mapa (doc 12, sección 7) en tile.
     *
     * @return el tile, o {@code null} si el carácter es un marcador de
     *         posición (spawns, Núcleo, zonas, cámaras) o no es de casilla
     */
    static Tile fromChar(char c) {
        return switch (c) {
            case '#' -> IndestructibleWall.INSTANCE;
            case '.' -> FloorTile.INSTANCE;
            case '+' -> new DestructibleBlock(GameConfig.CRATE_HP);
            case 'B' -> new ExplosiveBarrel(GameConfig.BARREL_HP);
            default -> null;
        };
    }
}
