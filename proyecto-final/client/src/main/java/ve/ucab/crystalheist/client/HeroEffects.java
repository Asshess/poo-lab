package ve.ucab.crystalheist.client;

/**
 * Indicadores de efectos de bonus activos sobre un héroe (F3 fase 6): los
 * que la fase 4 dejó para «pulir el HUD» (PROMPT-F3, fase 4: «Cliente:
 * sprites de bonus e indicadores (la fase 6 pule el HUD)»). El servidor
 * manda: los efectos ya se aplicaron ahí y viajan en el snapshot
 * ({@code camouflaged}, {@code boosterTicks}, {@code superchargeTicks} de
 * {@code SnapshotHero}); aquí solo se decide <b>cuáles</b> se dibujan y en
 * qué orden, para que el dibujo sea estable entre fotogramas y vistas.
 *
 * <p>Es puro (sin libGDX) para poder probarse sin GL: las vistas pintan un
 * punto por efecto con el color de su bonus ({@code GameView.Palette.
 * BONUS_*}). El camuflaje (RF-20) además dibuja al héroe translúcido; el
 * punto confirma que el efecto sigue activo.</p>
 */
public final class HeroEffects {

    /** Propulsor (velocidad y peso): {@code GameConfig} coeficiente 0,075. */
    public static final int BOOSTER = 0;
    /** Supercargador (cooldown a cero): ventana de {@code 01} §4.4. */
    public static final int SUPERCHARGER = 1;
    /** Camuflaje (RF-20): invisible a guardias y oculto en la niebla. */
    public static final int CAMOUFLAGE = 2;

    private HeroEffects() {
        // clase de utilidades puras: no se instanciana
    }

    /**
     * Efectos activos, en el orden fijo {@link #BOOSTER},
     * {@link #SUPERCHARGER}, {@link #CAMOUFLAGE} (solo los activados).
     *
     * @param camouflaged si el héroe está camuflado
     * @param booster si el propulsor está activo (ticks &gt; 0 en el
     *                snapshot; en el modo solo, {@code Hero.isBoosterActive})
     * @param supercharge si el Supercargador está activo (mismo criterio)
     * @return índices de efectos activos en el orden fijo (puede ser vacío)
     */
    public static int[] of(boolean camouflaged, boolean booster, boolean supercharge) {
        int n = (booster ? 1 : 0) + (supercharge ? 1 : 0) + (camouflaged ? 1 : 0);
        int[] activos = new int[n];
        int i = 0;
        if (booster) {
            activos[i++] = BOOSTER;
        }
        if (supercharge) {
            activos[i++] = SUPERCHARGER;
        }
        if (camouflaged) {
            activos[i++] = CAMOUFLAGE;
        }
        return activos;
    }
}