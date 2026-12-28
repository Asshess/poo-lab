package ve.ucab.crystalheist.client;

/**
 * Rebote del signo de alerta de guardia (F4 fase 2, S9 de {@code 07} §2:
 * «signo flotante con rebote»). Es <b>puro</b> (sin libGDX) y solo display:
 * el estado del guardia ({@code CHASE} → «!», {@code SEARCH} → «?») lo manda
 * el servidor en el snapshot.
 *
 * <p>Al {@linkplain #trigger activarse} (el guardia pasa a Persecución o
 * Búsqueda), el signo salta una parábola de {@value #HOP_HEIGHT_PX} px en
 * {@value #DURATION_SECONDS} s (pico en el mitad) y luego queda quieto: el
 * rebote marca la transición, no el estado sostenido.</p>
 */
public final class AlertBounce {

    /** Altura del salto (px de pantalla). */
    public static final float HOP_HEIGHT_PX = 12f;

    /** Duración del rebote (s). */
    public static final float DURATION_SECONDS = 0.4f;

    /** Segundos desde el disparo; {@code -1} = inactivo. */
    private float elapsed = -1f;

    /** Dispara el rebote (reinicia la cuenta si ya estaba activo). */
    public void trigger() {
        elapsed = 0f;
    }

    /**
     * Envejece el rebote; al terminar, el signo vuelve a su sitio.
     *
     * @param dt segundos desde el último fotograma
     */
    public void update(float dt) {
        if (elapsed < 0f) {
            return;
        }
        elapsed += Math.max(0f, dt);
        if (elapsed >= DURATION_SECONDS) {
            elapsed = -1f;
        }
    }

    /**
     * Desplazamiento hacia arriba del signo (px de pantalla): parábola
     * {@code 4·H·t·(1−t)} con {@code t} el progreso normalizado (pico
     * {@value #HOP_HEIGHT_PX} en el mitad); 0 si está inactivo.
     *
     * @return desplazamiento en px (≥ 0)
     */
    public float offsetY() {
        if (elapsed < 0f) {
            return 0f;
        }
        float t = elapsed / DURATION_SECONDS;
        return HOP_HEIGHT_PX * 4f * t * (1f - t);
    }

    /** @return true si el rebote sigue en curso. */
    public boolean active() {
        return elapsed >= 0f;
    }

    /** Apaga el rebote (partida nueva / revancha). */
    public void reset() {
        elapsed = -1f;
    }
}