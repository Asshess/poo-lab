package ve.ucab.crystalheist.client;

/**
 * Destello blanco de daño (F4 fase 2, S1 de {@code 07} §2: «sprite en
 * blanco 80 ms»). Es <b>puro</b> (sin libGDX) y solo display: la simulación
 * no lo conoce — el evento que lo dispara ({@code HERO_DAMAGED}) lo decide
 * el servidor.
 *
 * <p>Al activarse ({@link #trigger}) queda un temporizador de
 * {@value #FLASH_SECONDS} s; la opacidad baja linealmente del pico
 * ({@value #PEAK_ALPHA}) a 0. Re-dispararlo reinicia la cuenta (golpes
 * encadenados mantienen el héroe «en blanco»).</p>
 */
public final class DamageFlash {

    /** Duración del destello (s): el «sprite blanco 80 ms» del plan 07. */
    public static final float FLASH_SECONDS = 0.08f;

    /** Opacidad máxima del blanco al activarse. */
    public static final float PEAK_ALPHA = 0.9f;

    private float remaining;

    /** Activa (o reinicia) el destello. */
    public void trigger() {
        remaining = FLASH_SECONDS;
    }

    /**
     * Envejece el destello.
     *
     * @param dt segundos desde el último fotograma
     */
    public void update(float dt) {
        remaining = Math.max(0f, remaining - Math.max(0f, dt));
    }

    /** @return opacidad del blanco en {@code [0, PEAK_ALPHA]} (0 = inactivo). */
    public float alpha() {
        return remaining <= 0f ? 0f : PEAK_ALPHA * remaining / FLASH_SECONDS;
    }

    /** @return true si el destello sigue visible. */
    public boolean active() {
        return remaining > 0f;
    }

    /** Apaga el destello (partida nueva / revancha). */
    public void reset() {
        remaining = 0f;
    }
}