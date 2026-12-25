package ve.ucab.crystalheist.map;

/**
 * Parámetros de generación de un estilo de mapa (plan 14 §5 y
 * {@code docs/plan/mapgen_prototype.py}): un estilo es solo un conjunto de
 * números; agregar uno nuevo es agregar una constante aquí y un valor en el
 * enum de red {@link ve.ucab.crystalheist.net.MapStyle}.
 *
 * <p>Es un {@code record} inmutable: el generador recibe un estilo ya
 * construido y no lo modifica (patrón Strategy por datos).</p>
 *
 * @param name nombre visible del estilo
 * @param targetWalls muros objetivo que intenta colocar el generador
 * @param minSegment largo mínimo de un segmento de muro (casillas)
 * @param maxSegment largo máximo de un segmento de muro (casillas)
 * @param targetBlocks bloques destructibles objetivo
 * @param barrierChance probabilidad (0–1) de colocar la barrera superior
 */
public record MapStyle(String name, int targetWalls, int minSegment, int maxSegment,
                       int targetBlocks, double barrierChance) {

    /** Laberinto: pasillos largos y giros; emboscadas. */
    public static final MapStyle LABERINTO = new MapStyle("LABERINTO", 80, 3, 6, 46, 0.7);

    /** Abierto: plazas y mucho cruce de disparos. */
    public static final MapStyle ABIERTO = new MapStyle("ABIERTO", 48, 2, 4, 56, 0.5);

    /** Cruces: corredores largos y cruces; guardias predecibles y rutas largas. */
    public static final MapStyle CRUCES = new MapStyle("CRUCES", 64, 2, 8, 40, 0.9);

    public MapStyle {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("el estilo debe tener nombre");
        }
        if (targetWalls < 0 || targetBlocks < 0) {
            throw new IllegalArgumentException("los objetivos no pueden ser negativos");
        }
        if (minSegment < 1 || maxSegment < minSegment) {
            throw new IllegalArgumentException(
                    "segmento inválido: " + minSegment + ".." + maxSegment);
        }
        if (barrierChance < 0 || barrierChance > 1) {
            throw new IllegalArgumentException("barrierChance fuera de [0,1]: " + barrierChance);
        }
    }

    /**
     * Traduce el estilo que viaja por la red (enum del lobby) a sus
     * parámetros de generación.
     *
     * @param style estilo de red
     * @return los parámetros correspondientes
     */
    public static MapStyle from(ve.ucab.crystalheist.net.MapStyle style) {
        if (style == null) {
            throw new NullPointerException("style no puede ser null");
        }
        return switch (style) {
            case LABERINTO -> LABERINTO;
            case ABIERTO -> ABIERTO;
            case CRUCES -> CRUCES;
        };
    }
}
