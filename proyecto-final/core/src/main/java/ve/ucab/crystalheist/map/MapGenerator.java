package ve.ucab.crystalheist.map;

/**
 * Generador de mapas (plan 14 §8): recibe una semilla y un estilo y
 * devuelve un mapa válido (o el de respaldo, marcado con
 * {@link GeneratedMap#fallback()}).
 *
 * <p>Interfaz con dos implementaciones: {@link RuleBasedMapGenerator}
 * (algoritmo procedural) y {@link FixedMapGenerator} (respaldo
 * {@code vault01}).</p>
 */
public interface MapGenerator {

    /**
     * Genera un mapa para una partida.
     *
     * @param seed semilla (misma semilla + mismo estilo → mismo mapa)
     * @param style parámetros del estilo elegido en el lobby
     * @return el mapa generado (nunca {@code null}); si no se logra un mapa
     *         válido en los intentos máximos, la implementación de respaldo
     */
    GeneratedMap generate(long seed, MapStyle style);
}
