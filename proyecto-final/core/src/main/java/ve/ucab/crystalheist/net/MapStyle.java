package ve.ucab.crystalheist.net;

/**
 * Estilos de generación de mapas (plan 14 y
 * {@code docs/plan/mapgen_prototype.py}): el anfitrión elige el estilo en el
 * lobby y el servidor genera la cuadrícula con esa semilla y ese estilo.
 *
 * <p>Los parámetros de cada estilo (densidad de segmentos, tolerancias,
 * etc.) viven en el generador de la fase 4 (paquete {@code map}); este enum
 * solo es el valor de red.</p>
 */
public enum MapStyle {

    /** Laberinto: pasillos estrechos y ramificaciones. */
    LABERINTO,
    /** Abierto: pocas paredes, campos de visión largos. */
    ABIERTO,
    /** Cruces: estructura en cruces simétricos. */
    CRUCES;

    /**
     * Devuelve el estilo que corresponde a un byte de red.
     *
     * @param code byte leído de la red
     * @return el estilo, o {@code null} si no existe
     */
    public static MapStyle fromCode(int code) {
        if (code < 0 || code >= values().length) {
            return null;
        }
        return values()[code];
    }
}
