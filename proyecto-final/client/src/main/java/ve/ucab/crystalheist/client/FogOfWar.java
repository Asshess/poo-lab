package ve.ucab.crystalheist.client;

/**
 * Niebla de guerra (F3 fase 6, decisión 10 de {@code PROMPT-F3.md}):
 * <b>oscurecimiento simple</b> por casilla según la distancia al héroe
 * local. No es la versión «bonita» con agujeros de luz (A1 de {@code 07},
 * recortada por {@code 03} §8 punto 5): solo oscurece lo que queda lejos
 * del héroe, para que la partida se lea con el centro mandando y los
 * bordes respirando.
 *
 * <p>Es puro (sin libGDX) para poder probarse sin GL: las vistas dibujan
 * un rectángulo negro con la opacidad que devuelve {@link #alphaAt} por
 * cada casilla visible. El servidor no lo conoce: la niebla es solo
 * display (la detección autoritativa de guardias y camuflaje la decide el
 * servidor, RF-08/RF-20).</p>
 */
public final class FogOfWar {

    /**
     * Radio (en casillas) con visibilidad completa: dentro, opacidad 0.
     * Cubre el cono de visión de un guardia (5 casillas, {@code 05}) con
     * margen: lo que el jugador puede ver por mecánica, la niebla no lo
     * tapa.
     */
    public static final float RADIUS_FULL = 6f;

    /** Radio (en casillas) a partir del cual el oscurecimiento es máximo. */
    public static final float RADIUS_MAX = 10f;

    /**
     * Opacidad máxima del negro. 0.8 deja ver apenas la retícula lejos del
     * héroe (el mapa se intuye) sin regalar detalle: la versión «bonita»
     * ocultaría por completo a los rivales sin brillo (A1, recortada).
     */
    public static final float MAX_ALPHA = 0.8f;

    private FogOfWar() {
        // clase de utilidades puras: no se instanciana
    }

    /**
     * Opacidad del negro para una casilla a {@code distTiles} casillas del
     * héroe local: 0 dentro de {@link #RADIUS_FULL},
     * {@link #MAX_ALPHA} fuera de {@link #RADIUS_MAX} y una rampa lineal
     * entre ambos (sin números mágicos sueltos: los tres viven aquí).
     *
     * @param distTiles distancia euclídea (en casillas) al héroe local
     * @return opacidad en {@code [0, MAX_ALPHA]}
     */
    public static float alphaAt(float distTiles) {
        if (distTiles <= RADIUS_FULL) {
            return 0f;
        }
        if (distTiles >= RADIUS_MAX) {
            return MAX_ALPHA;
        }
        float t = (distTiles - RADIUS_FULL) / (RADIUS_MAX - RADIUS_FULL);
        return t * MAX_ALPHA;
    }
}