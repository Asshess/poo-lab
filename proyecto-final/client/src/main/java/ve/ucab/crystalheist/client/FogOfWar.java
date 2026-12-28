package ve.ucab.crystalheist.client;

import java.util.List;

/**
 * Niebla de guerra (F3 fase 6, decisión 10 de {@code PROMPT-F3.md};
 * upgrade con luces en F4 fase 3, A1 de {@code 07}): capa de oscurecimiento
 * por casilla según la distancia al héroe local, con <b>agujeros de luz</b>
 * alrededor de las fuentes que brillan — cada jugador con cristales (radio
 * {@code glowRadius}), los cristales sueltos y el Núcleo (resplandor con
 * seno, {@code 06} §5).
 *
 * <p>La rampa base se mantiene (decisión 10: «cerca se ve, lejos se
 * oscurece»); las luces <em>restan</em> opacidad dentro de su radio, de
 * modo que el centro de una fuente queda despejado y el borde del radio
 * vuelve a la niebla base. Consecuencia de juego (solo display): un rival
 * <b>con brillo</b> (lleva cristales y no está camuflado) abre su propio
 * agujero de luz y se ve desde lejos —el brillo delata, RF-13—, mientras que
 * un rival <b>sin brillo</b> (camuflado o sin cristales) no abre agujero y
 * queda tapado por la capa oscura cuando está lejos del héroe y de las
 * luces. La detección autoritativa (guardias, camuflaje) la decide el
 * servidor; la niebla es solo presentación.</p>
 *
 * <p>Es puro (sin libGDX) para poder probarse sin GL. El servidor no lo
 * conoce.</p>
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
     * héroe (el mapa se intuye) sin regalar detalle.
     */
    public static final float MAX_ALPHA = 0.8f;

    /**
     * Radio (en casillas) del agujero de luz de un cristal suelto. Los
     * cristales que lleva un héroe no suman luz propia: van dentro del
     * agujero de {@code glowRadius} de su portador.
     */
    public static final float CRYSTAL_LIGHT_RADIUS = 2.5f;

    /** Radio base (en casillas) del resplandor del Núcleo, sin pulso. */
    public static final float CORE_LIGHT_BASE = 3f;

    /** Amplitud (en casillas) del pulso seno del Núcleo. */
    public static final float CORE_LIGHT_AMP = 0.75f;

    /** Período (en segundos) del pulso seno del Núcleo ({@code 06} §5). */
    public static final float CORE_LIGHT_PERIOD_SECONDS = 2f;

    private FogOfWar() {
        // clase de utilidades puras: no se instanciana
    }

    /**
     * Una fuente de luz que abre un agujero en la niebla: en su centro la
     * opacidad baja a 0 y crece linealmente hasta la niebla base en el
     * borde del radio.
     *
     * @param x      columna (unidades de casilla) del centro
     * @param y      fila (unidades de casilla) del centro
     * @param radius radio del agujero en casillas (≤ 0 = sin efecto)
     */
    public record Light(float x, float y, float radius) {
    }

    /**
     * Opacidad del negro para una casilla a {@code distTiles} casillas del
     * héroe local, sin luces: 0 dentro de {@link #RADIUS_FULL},
     * {@link #MAX_ALPHA} fuera de {@link #RADIUS_MAX} y una rampa lineal
     * entre ambos (sin números mágicos sueltos: los tres viven aquí). Es la
     * base a la que restan las luces {@link #alphaAt(float, float, float, List)}.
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

    /**
     * Opacidad final de una casilla en {@code (x, y)} teniendo en cuenta la
     * distancia al héroe local y las fuentes de luz: la rampa base se
     * multiplica por el «punch» de la luz más cercana (0 en el centro de una
     * luz, 1 fuera de todas). Una casilla dentro del radio de una luz queda
     * más despejada; sin luces, equivale a {@link #alphaAt(float)}.
     *
     * @param distHero distancia euclídea (casillas) de la casilla al héroe local
     * @param x        columna (casillas) de la casilla
     * @param y        fila (casillas) de la casilla
     * @param lights   fuentes de luz del fotograma (puede ser vacía)
     * @return opacidad en {@code [0, MAX_ALPHA]}
     */
    public static float alphaAt(float distHero, float x, float y, List<Light> lights) {
        float base = alphaAt(distHero);
        if (base <= 0f || lights == null || lights.isEmpty()) {
            return base;
        }
        float punch = 1f;
        for (Light light : lights) {
            if (light == null || light.radius() <= 0f) {
                continue; // sin brillo: no abre agujero
            }
            float d = (float) Math.hypot(x - light.x(), y - light.y());
            float f = Math.min(1f, d / light.radius()); // 0 centro → 1 borde/fuera
            if (f < punch) {
                punch = f;
            }
        }
        return base * punch;
    }

    /**
     * Radio (en casillas) del resplandor del Núcleo en un instante dado:
     * oscila con seno entre {@code CORE_LIGHT_BASE - CORE_LIGHT_AMP} y
     * {@code CORE_LIGHT_BASE + CORE_LIGHT_AMP} ({@code 06} §5). Puro: la
     * vista le pasa los segundos transcurridos.
     *
     * @param seconds segundos transcurridos (fase del pulso)
     * @return radio del agujero de luz del Núcleo
     */
    public static float coreLightRadius(float seconds) {
        double phase = 2d * Math.PI * seconds / CORE_LIGHT_PERIOD_SECONDS;
        return CORE_LIGHT_BASE + CORE_LIGHT_AMP * (float) Math.sin(phase);
    }
}