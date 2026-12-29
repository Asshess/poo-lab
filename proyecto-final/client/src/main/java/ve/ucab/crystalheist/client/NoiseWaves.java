package ve.ucab.crystalheist.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Olas de ruido del cliente (F4 M1, doc 16 §M1): registro puro de los ruidos
 * que el servidor ha anunciado ({@code NOISE_EMITTED}) con su punto, su radio
 * y su instante de llegada. Cada ola vive {@link #WAVE_LIFETIME_SECONDS}
 * segundos de reloj local —solo display— y el dibujante ({@code OnlineView})
 * las pinta como círculos concéntricos tenues que se expanden y se apagan.
 *
 * <p>Clase pura (sin libGDX) para poder testear el ciclo de vida completo
 * (spawn, expiración, orden) sin OpenGL, igual que {@link FogOfWar} o
 * {@link EdgeArrow}. El reloj se pasa por parámetro (regla de oro 5: nada de
 * {@code System.currentTimeMillis()} regado dentro de la lógica).</p>
 */
public final class NoiseWaves {

    /** Segundos de vida de una ola antes de expirar (solo display). */
    public static final float WAVE_LIFETIME_SECONDS = 1.1f;
    /** Anillos concéntricos dibujados por ola (decoración pura). */
    public static final int RINGS = 3;

    /**
     * Una ola viva: punto y radio en casillas, con su progreso 0→1 dentro de
     * {@link #WAVE_LIFETIME_SECONDS}.
     *
     * @param x      columna del ruido (centro de casilla, flotante)
     * @param y      fila del ruido (centro de casilla, flotante)
     * @param radius radio del ruido en casillas (ya escalado por el mutador)
     * @param age    segundos vividos desde la llegada del evento
     */
    public record Wave(float x, float y, float radius, float age) {

        /** @return progreso 0→1 de la ola (0 = recién nacida, 1 = expirando). */
        public float progress() {
            return Math.min(1f, age / WAVE_LIFETIME_SECONDS);
        }
    }

    private record Entry(float x, float y, float radius, float bornSeconds) {
    }

    private final List<Entry> waves = new ArrayList<>();

    /**
     * Registra una ola nueva (llega un {@code NOISE_EMITTED}). El reloj de la
     * ola es el que pase el dibujante en segundos (monotono, p. ej.
     * {@code System.nanoTime() / 1e9}): la expiración no depende del reloj de
     * pared, así que un salto del mismo no borra ni congela olas.
     *
     * @param x             columna del ruido (casillas flotantes)
     * @param y             fila del ruido (casillas flotantes)
     * @param radius        radio del ruido en casillas
     * @param nowSeconds    reloj monotono actual (segundos)
     */
    public void spawn(float x, float y, float radius, float nowSeconds) {
        waves.add(new Entry(x, y, radius, nowSeconds));
    }

    /**
     * Retira las olas expiradas ({@link #WAVE_LIFETIME_SECONDS} de vida).
     *
     * @param nowSeconds reloj monotono actual (segundos)
     */
    public void update(float nowSeconds) {
        Iterator<Entry> it = waves.iterator();
        while (it.hasNext()) {
            if (nowSeconds - it.next().bornSeconds() >= WAVE_LIFETIME_SECONDS) {
                it.remove();
            }
        }
    }

    /**
     * Las olas vivas con su edad, en orden de llegada. Solo lectura: el
     * dibujante no puede alterar el registro.
     *
     * @param nowSeconds reloj monotono actual (segundos)
     * @return olas vivas (lista nueva; vacía si todas expiraron)
     */
    public List<Wave> active(float nowSeconds) {
        List<Wave> out = new ArrayList<>(waves.size());
        for (Entry e : waves) {
            out.add(new Wave(e.x(), e.y(), e.radius(), nowSeconds - e.bornSeconds()));
        }
        return List.copyOf(out);
    }

    /** @return {@code true} si no hay ninguna ola viva (para el pintado). */
    public boolean isEmpty() {
        return waves.isEmpty();
    }

    /** Borra todas las olas (revancha nueva: no heredan de la partida viva). */
    public void clear() {
        waves.clear();
    }
}