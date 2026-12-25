package ve.ucab.crystalheist.map;

/**
 * Resultado de generar un mapa (plan 14 §8): el mapa ya cargado en memoria,
 * la semilla y el estilo con que se pidió, cuántos intentos costó y si hubo
 * que caer al mapa de respaldo.
 *
 * @param map mapa generado (o respaldo si {@code fallback})
 * @param seed semilla pedida al generador
 * @param style estilo pedido al generador
 * @param attempts intentos consumidos (0 si el respaldo se usó directamente)
 * @param fallback true si el mapa es el de respaldo ({@code vault01})
 */
public record GeneratedMap(WorldMap map, long seed, MapStyle style, int attempts,
                           boolean fallback) {

    public GeneratedMap {
        if (map == null) {
            throw new NullPointerException("map no puede ser null");
        }
        if (style == null) {
            throw new NullPointerException("style no puede ser null");
        }
        if (attempts < 0) {
            throw new IllegalArgumentException("attempts no puede ser negativo: " + attempts);
        }
    }
}
