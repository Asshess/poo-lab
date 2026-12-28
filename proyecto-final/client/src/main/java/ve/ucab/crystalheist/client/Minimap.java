package ve.ucab.crystalheist.client;

/**
 * Minimapa (F4 fase 3, A2 de {@code 07}): cuadro pequeño en una esquina con
 * la posición propia, las zonas de escape, los cristales sueltos, el Núcleo
 * y <b>los rivales solo si brillan</b> (llevan cristales y no están
 * camuflados) — la regla de {@code 07} A2. Es la misma idea que la niebla
 * con luces (A1): el brillo delata.
 *
 * <p>Puro (sin libGDX): calcula la geometría del cuadro y el escalado
 * mundo→minimapa; las vistas leen el snapshot / el mundo y dibujan cada
 * entidad con estos helpers. El servidor no lo conoce (solo display).</p>
 *
 * <p>La orientación cuadre con la vista del mundo: el norte (fila grande)
 * queda arriba, igual que en el mundo (la vista voltea Y con
 * {@code worldH - (row+1)*tile}).</p>
 */
public final class Minimap {

    /** Anchura del cuadro en píxeles. */
    public static final int WIDTH_PX = 150;

    /** Margen (píxeles) desde la esquina inferior derecha de la pantalla. */
    public static final int MARGIN_PX = 10;

    /** Lado (píxeles) de los puntos (cristales, héroe, rivales, Núcleo). */
    public static final float DOT_PX = 4f;

    private Minimap() {
        // clase de utilidades puras: no se instanciana
    }

    /** Alto del cuadro manteniendo la proporción del mapa ({@code rows/cols}). */
    public static float height(int cols, int rows) {
        return WIDTH_PX * rows / (float) cols;
    }

    /**
     * Borde izquierdo del cuadro (esquina inferior derecha, con margen).
     * Coordenadas de pantalla de libGDX (Y hacia arriba).
     */
    public static float left(int screenW) {
        return screenW - WIDTH_PX - MARGIN_PX;
    }

    /**
     * Borde inferior del cuadro en coordenadas Y-up de libGDX: la esquina
     * inferior derecha se ancla desde abajo, así que el cuadro vive en
     * {@code [bottom, bottom + height]} (el HUD va arriba, sin chocar).
     */
    public static float bottom() {
        return MARGIN_PX;
    }

    /**
     * Columna del mundo → offset X (píxeles) dentro del cuadro.
     *
     * @param col  columna del mundo (unidades de casilla, puede fraccionaria)
     * @param cols columnas del mapa
     * @return offset X en {@code [0, WIDTH_PX]}
     */
    public static float px(float col, int cols) {
        return col / (float) cols * WIDTH_PX;
    }

    /**
     * Fila del mundo → offset Y (píxeles) dentro del cuadro, con el norte
     * arriba (fila 0 = sur = abajo del cuadro, como en el mundo).
     *
     * @param row  fila del mundo (unidades de casilla)
     * @param rows filas del mapa
     * @param boxH alto del cuadro en píxeles ({@link #height})
     * @return offset Y en {@code [0, boxH]}
     */
    public static float py(float row, int rows, float boxH) {
        return (1f - row / (float) rows) * boxH;
    }

    /**
     * Regla de {@code 07} A2: un rival aparece en el minimapa <b>solo si
     * brilla</b> —lleva cristales ({@code carried > 0}) y no está camuflado—.
     * Sin brillo no delata, así que se oculta.
     *
     * @param carried     cristales que lleva el rival
     * @param camouflaged si el rival está camuflado (RF-20)
     * @return {@code true} si el rival debe dibujarse en el minimapa
     */
    public static boolean showsRival(int carried, boolean camouflaged) {
        return carried > 0 && !camouflaged;
    }
}