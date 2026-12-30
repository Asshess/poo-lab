package ve.ucab.crystalheist.client;

/**
 * Números y textos flotantes (F4 fase 2, A8 de {@code 07} §3: «texto que
 * sube y se desvanece»: el daño recibido {@code -N} y el {@code cristal +1}
 * de la recogida). Es <b>puro</b> (sin libGDX) y solo display: la simulación
 * no lo conoce.
 *
 * <p>Las posiciones viven en <b>unidades de casilla del modelo</b> (Y hacia
 * abajo); el texto «sube» restando Y cada fotograma ({@link #RISE_TILES_PER_SEC})
 * y se desvanece linealmente con su vida ({@link #LIFETIME_SECONDS}). El
 * pool tiene capacidad fija y cursor circular: nunca crece sin cota.</p>
 *
 * <p>No usa azar: dos llamadas idénticas producen estados idénticos (los
 * tests no necesitan semilla).</p>
 */
public final class FloatingTexts {

    /** Texto de daño ({@code -N}): la vista lo pinta en {@code Palette.WHITE}. */
    public static final int KIND_DAMAGE = 0;
    /** Texto de recogida ({@code cristal +1}): la vista lo pinta en {@code Palette.CRYSTAL}. */
    public static final int KIND_CRYSTAL = 1;

    /** Velocidad de subida (casillas/s; en el modelo, Y disminuye). */
    public static final float RISE_TILES_PER_SEC = 0.9f;

    /** Vida total del texto (s): al agotarla, el slot muere. */
    public static final float LIFETIME_SECONDS = 0.9f;

    private final int capacity;
    private final boolean[] alive;
    private final String[] text;
    private final float[] x;
    private final float[] y;
    private final int[] kind;
    private final float[] life;
    private int cursor;

    /**
     * @param capacity número fijo de slots
     */
    public FloatingTexts(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("el pool necesita capacidad > 0");
        }
        this.capacity = capacity;
        this.alive = new boolean[capacity];
        this.text = new String[capacity];
        this.x = new float[capacity];
        this.y = new float[capacity];
        this.kind = new int[capacity];
        this.life = new float[capacity];
    }

    /**
     * Lanza un texto en {@code (x, y)} (casillas del modelo).
     *
     * @param text lo que se pinta (p. ej. {@code "-12"} o {@code "cristal +1"})
     * @param x columna (casillas)
     * @param y fila (casillas, hacia abajo)
     * @param kind {@link #KIND_DAMAGE} o {@link #KIND_CRYSTAL}
     */
    public void spawn(String text, float x, float y, int kind) {
        if (text == null || text.isBlank()) {
            return;
        }
        int i = slot();
        alive[i] = true;
        this.text[i] = text;
        this.x[i] = x;
        this.y[i] = y;
        this.kind[i] = kind;
        life[i] = LIFETIME_SECONDS;
    }

    /**
     * Avanza los textos: suben ({@code y} disminuye) y envejecen; los que
     * agotan su vida mueren.
     *
     * @param dt segundos desde el último fotograma
     */
    public void update(float dt) {
        float step = Math.max(0f, dt);
        for (int i = 0; i < capacity; i++) {
            if (!alive[i]) {
                continue;
            }
            life[i] -= step;
            if (life[i] <= 0f) {
                alive[i] = false;
                text[i] = null;
                continue;
            }
            y[i] -= RISE_TILES_PER_SEC * step;
        }
    }

    /** Limpia todos los textos (partida nueva / revancha). */
    public void reset() {
        java.util.Arrays.fill(alive, false);
        java.util.Arrays.fill(text, null);
        cursor = 0;
    }

    /** @return número de slots del pool (la vista itera {@code 0..size()}). */
    public int size() {
        return capacity;
    }

    /** @return true si el slot {@code i} tiene un texto vivo. */
    public boolean alive(int i) {
        return alive[i];
    }

    /** @return el texto del slot {@code i}. */
    public String text(int i) {
        return text[i];
    }

    /** @return X del slot {@code i} (casillas). */
    public float x(int i) {
        return x[i];
    }

    /** @return Y del slot {@code i} (casillas, hacia abajo; sube con el tiempo). */
    public float y(int i) {
        return y[i];
    }

    /** @return {@link #KIND_DAMAGE} o {@link #KIND_CRYSTAL} del slot {@code i}. */
    public int kind(int i) {
        return kind[i];
    }

    /** @return opacidad restante en {@code [0, 1]} (vida normalizada). */
    public float alpha(int i) {
        return Math.max(0f, Math.min(1f, life[i] / LIFETIME_SECONDS));
    }

    /** Slot muerto más cercano al cursor; si está lleno, el del cursor. */
    private int slot() {
        for (int k = 0; k < capacity; k++) {
            int i = (cursor + k) % capacity;
            if (!alive[i]) {
                cursor = (i + 1) % capacity;
                return i;
            }
        }
        int i = cursor;
        cursor = (cursor + 1) % capacity;
        return i;
    }
}