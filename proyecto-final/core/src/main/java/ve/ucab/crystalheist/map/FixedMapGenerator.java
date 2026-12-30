package ve.ucab.crystalheist.map;

/**
 * Generador de respaldo (plan 14 §8, tarea 2.18): ignora semilla y estilo y
 * devuelve siempre {@code vault01}, que también cumple las 8 reglas
 * (test de respaldo). Es la red de seguridad cuando
 * {@link RuleBasedMapGenerator} agota sus intentos.
 */
public final class FixedMapGenerator implements MapGenerator {

    /**
     * Ignora {@code seed} y {@code style}: siempre devuelve {@code vault01}
     * (el respaldo también pasa las 8 reglas). Si el recurso no carga es un bug
     * del build, no un caso de juego.
     *
     * @param seed ignorada (el respaldo es fijo)
     * @param style ignorado (el respaldo es fijo)
     * @return el mapa de respaldo envuelto en {@link GeneratedMap}
     */
    @Override
    public GeneratedMap generate(long seed, MapStyle style) {
        WorldMap map;
        try {
            map = MapLoader.loadVault01();
        } catch (MapIntegrityException e) {
            // El mapa de respaldo es un recurso empaquetado: si no carga, es
            // un bug del build, no un caso de juego.
            throw new IllegalStateException("vault01 no carga del build", e);
        }
        return new GeneratedMap(map, seed, style, 0, true);
    }
}
