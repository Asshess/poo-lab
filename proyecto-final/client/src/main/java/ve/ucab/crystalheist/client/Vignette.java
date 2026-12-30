package ve.ucab.crystalheist.client;

/**
 * Viñeta roja de vida crítica y pulsos dramáticos (F4 fase 2, A11 de
 * {@code 07} §3: «latido cuando HP &lt; 25 % + viñeta roja»; el borde del S7
 * reutiliza el pulso). Es <b>pura</b> (sin libGDX) y solo display: el HP lo
 * manda el servidor y el umbral es una constante de presentación del
 * cliente (como las de {@link FogOfWar}).
 *
 * <p>{@link #alphaAt} vale 0 por encima del umbral y sube linealmente hasta
 * {@value #MAX_ALPHA} con la vida a 0; {@link #pulseAlpha} es un seno
 * {@code [0, 1]} con el período que pidan los llamantes (el latido de la
 * viñeta imita un pulso cardíaco, el borde de la cuenta final late más
 * rápido).</p>
 */
public final class Vignette {

    /** Umbral de vida crítica (fracción): por debajo, latido + viñeta. */
    public static final float HP_THRESHOLD = 0.25f;

    /** Opacidad máxima de la viñeta (con vida a 0 y pulso a tope). */
    public static final float MAX_ALPHA = 0.42f;

    /** Período del pulso de la viñeta (s): ~70 pulsos por minuto. */
    public static final float PULSE_PERIOD_SECONDS = 0.85f;

    /** Período del pulso del borde de la cuenta final (s): más urgente. */
    public static final float BORDER_PULSE_PERIOD_SECONDS = 0.55f;

    private Vignette() {
        // clase de utilidades puras: no se instanciana
    }

    /**
     * Opacidad de la viñeta para una fracción de vida: 0 en y por encima del
     * umbral, rampa lineal hasta {@value #MAX_ALPHA} con la vida a 0.
     *
     * @param hpFraction fracción de vida ({@code hp / maxHp})
     * @return opacidad en {@code [0, MAX_ALPHA]}
     */
    public static float alphaAt(float hpFraction) {
        if (hpFraction >= HP_THRESHOLD) {
            return 0f;
        }
        float t = Math.min(1f, Math.max(0f, 1f - hpFraction / HP_THRESHOLD));
        return t * MAX_ALPHA;
    }

    /**
     * Pulso sinusoidal en {@code [0, 1]} con período {@code periodSeconds}.
     *
     * @param seconds reloj del efecto (segundos acumulados)
     * @param periodSeconds período del pulso (&gt; 0)
     * @return opacidad pulsante en {@code [0, 1]}
     * @throws IllegalArgumentException si el período no es positivo
     */
    public static float pulseAlpha(float seconds, float periodSeconds) {
        if (periodSeconds <= 0f) {
            throw new IllegalArgumentException("el período del pulso debe ser > 0");
        }
        float s = (float) Math.sin(2f * (float) Math.PI * seconds / periodSeconds);
        return 0.5f + 0.5f * s;
    }
}