package ve.ucab.crystalheist.client;

/**
 * Barra de vida con retraso (F4 fase 2, S6 de {@code 07} §2: «dos barras, la
 * roja interpola» — la barra principal baja al instante y una copia roja se
 * queda atrás y la alcanza después). Es <b>pura</b> (sin libGDX) y solo
 * display: el HP real lo manda el servidor (snapshot o {@code Hero}).
 *
 * <p>Reglas: al <b>bajar</b> el objetivo, la espera {@link #DELAY_SECONDS} s
 * y luego la copia desciende a {@link #SPEED} fracciones/s; al
 * <b>subir</b> (curación o respawn) la copia sube al instante (el retraso
 * solo castiga el daño). La vista pinta la copia (roja) debajo de la barra
 * principal.</p>
 */
public final class HpBarTrail {

    /** Espera (s) antes de que la copia empiece a bajar tras un daño. */
    public static final float DELAY_SECONDS = 0.35f;

    /** Velocidad de la copia (fracciones de barra por segundo). */
    public static final float SPEED = 0.6f;

    private float trail = 1f;
    private float target = 1f;
    private float delayLeft;

    /**
     * Fija el objetivo (fracción de HP en {@code [0, 1]}). Si sube, la copia
     * lo sigue al instante; si baja, se programa el retraso.
     *
     * @param fraction fracción de vida ({&lt; 0} → 0, {@code > 1} → 1)
     */
    public void setTarget(float fraction) {
        float clamped = Math.max(0f, Math.min(1f, fraction));
        if (clamped > target) {
            trail = clamped; // curación/respawn: sin retraso
        } else if (clamped < target) {
            delayLeft = DELAY_SECONDS; // daño nuevo: se reinicia la espera
        }
        target = clamped;
    }

    /**
     * Avanza la copia: cuenta la espera y, terminada, desciende hacia el
     * objetivo a {@link #SPEED}. Si el fotograma pisa la espera entera, el
     * tiempo sobrante cae sobre el descenso (sin perderlo).
     *
     * @param dt segundos desde el último fotograma
     */
    public void update(float dt) {
        float step = Math.max(0f, dt);
        if (delayLeft > 0f) {
            float espera = Math.min(step, delayLeft);
            delayLeft -= espera;
            step -= espera; // el sobrante cae sobre la descenso
        }
        if (step > 0f && trail > target) {
            trail = Math.max(target, trail - SPEED * step);
        }
    }

    /** @return la fracción de la copia roja en {@code [0, 1]}. */
    public float fraction() {
        return Math.max(0f, Math.min(1f, trail));
    }

    /** Devuelve la barra a vida llena (partida nueva / revancha). */
    public void reset() {
        trail = 1f;
        target = 1f;
        delayLeft = 0f;
    }
}