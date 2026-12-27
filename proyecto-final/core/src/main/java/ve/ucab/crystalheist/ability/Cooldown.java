package ve.ucab.crystalheist.ability;

/**
 * Temporizador de cooldown con reloj inyectado (regla de oro 4: nunca el
 * reloj del sistema). El reloj es el tiempo acumulado en segundos del
 * {@code World}, de modo que la partida es determinista.
 */
public final class Cooldown {

    private final float durationSeconds;
    private float readyAtSeconds;

    /**
     * @param durationSeconds duración del cooldown en segundos (&ge; 0)
     */
    public Cooldown(float durationSeconds) {
        if (durationSeconds < 0f) {
            throw new IllegalArgumentException("la duración no puede ser negativa: " + durationSeconds);
        }
        this.durationSeconds = durationSeconds;
    }

    /**
     * @param now tiempo actual en segundos del mundo
     * @return true si el cooldown ya venció
     */
    public boolean isReady(float now) {
        return now >= readyAtSeconds;
    }

    /**
     * Inicia (o reinicia) la cuenta desde {@code now}.
     */
    public void start(float now) {
        readyAtSeconds = now + durationSeconds;
    }

    /**
     * Deja el cooldown listo de inmediato («cooldown a cero», Supercargador
     * RF-19): el reloj interno vuelve a su valor inicial, así que
     * {@link #isReady(float)} devuelve true en cualquier instante.
     */
    public void reset() {
        readyAtSeconds = 0f;
    }

    /**
     * @param now tiempo actual en segundos del mundo
     * @return segundos que faltan (0 cuando está listo)
     */
    public float remainingAt(float now) {
        return Math.max(0f, readyAtSeconds - now);
    }

    /** @return duración completa del cooldown en segundos (para el HUD). */
    public float durationSeconds() {
        return durationSeconds;
    }
}
