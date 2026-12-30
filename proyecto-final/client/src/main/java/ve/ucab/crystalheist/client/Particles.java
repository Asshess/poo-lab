package ve.ucab.crystalheist.client;

import java.util.Random;

/**
 * Sistema de partículas con pool de capacidad fija (F4 fase 2, S3 de
 * {@code 07} §2: «bloque roto, disparo e impacto»). Es <b>puro</b> (sin
 * libGDX) y solo display: la simulación no lo conoce.
 *
 * <p>Las partículas viven en <b>unidades de casilla del modelo</b> (Y hacia
 * abajo, como el {@code World}); la vista las convierte a píxeles al
 * dibujar. Cada partícula tiene velocidad, gravedad y vida propias; el pool
 * reutiliza huecos muertos (cursor circular: si está lleno, sobrescribe el
 * slot del cursor — nunca crece sin cota).</p>
 *
 * <p>El ruido de los ráfagos usa un {@link Random} inyectado (regla de oro
 * 4): con la misma semilla y el mismo orden de llamadas, la trayectoria es
 * idéntica (los tests lo fijan).</p>
 */
public final class Particles {

    /** Escombros de bloque roto (color CRATE en la vista). */
    public static final int KIND_BLOCK = 0;
    /** Fogonazo del disparo (blanco). */
    public static final int KIND_SHOT = 1;
    /** Chispa de impacto (resplandor). */
    public static final int KIND_IMPACT = 2;
    /** Estallido de la explosión de trampa (ámbar TRAP). */
    public static final int KIND_EXPLOSION = 3;
    /** Polvo del salto corto (F4 M9; gris camuflaje en la vista). */
    public static final int KIND_DASH = 4;

    /** Gravedad de los escombros (casillas/s²); el resto cae menos o nada. */
    private static final float GRAVITY_BLOCK = 6f;
    private static final float GRAVITY_IMPACT = 2f;
    private static final float GRAVITY_EXPLOSION = 3f;
    /** Gravedad del polvo del dash: se asienta despacio (es tierra, no chispa). */
    private static final float GRAVITY_DASH = 1f;

    /** Rozamiento lineal de la velocidad (1/s). */
    private static final float DRAG = 1.5f;

    private final int capacity;
    private final Random rng;
    private final boolean[] alive;
    private final float[] x;
    private final float[] y;
    private final float[] vx;
    private final float[] vy;
    private final float[] gravity;
    private final float[] life;
    private final float[] maxLife;
    private final float[] sizeTiles;
    private final int[] kind;
    private int cursor;

    /**
     * @param capacity número fijo de slots (el pool nunca lo sobrepasa)
     * @param seed semilla inyectada del ruido de los ráfagos (regla de oro 4)
     */
    public Particles(int capacity, long seed) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("el pool necesita capacidad > 0");
        }
        this.capacity = capacity;
        this.rng = new Random(seed);
        this.alive = new boolean[capacity];
        this.x = new float[capacity];
        this.y = new float[capacity];
        this.vx = new float[capacity];
        this.vy = new float[capacity];
        this.gravity = new float[capacity];
        this.life = new float[capacity];
        this.maxLife = new float[capacity];
        this.sizeTiles = new float[capacity];
        this.kind = new int[capacity];
    }

    /** Ráfaga de escombros al romper un bloque ({@code col}, {@code row} en casillas). */
    public void burstBlock(float col, float row) {
        burst(col, row, KIND_BLOCK, 12, 1.5f, 3.5f, GRAVITY_BLOCK, 0.45f, 0.75f,
                0.08f, 0.16f, 2f * (float) Math.PI);
    }

    /** Fogonazo del disparo en {@code (x, y)} hacia {@code (dirX, dirY)} (casillas). */
    public void burstShot(float x, float y, float dirX, float dirY) {
        float base = (float) Math.atan2(dirY, dirX);
        burstCone(x, y, KIND_SHOT, 5, base, 0.5f, 3f, 5f, 0f, 0.1f, 0.2f,
                0.05f, 0.09f);
    }

    /** Chispas radiales de impacto en {@code (x, y)} (casillas). */
    public void burstImpact(float x, float y) {
        burst(x, y, KIND_IMPACT, 7, 1f, 3f, GRAVITY_IMPACT, 0.2f, 0.4f,
                0.05f, 0.1f, 2f * (float) Math.PI);
    }

    /** Estallido radial de la explosión de trampa en {@code (x, y)} (casillas). */
    public void burstExplosion(float x, float y) {
        burst(x, y, KIND_EXPLOSION, 16, 2f, 5f, GRAVITY_EXPLOSION, 0.3f, 0.6f,
                0.06f, 0.14f, 2f * (float) Math.PI);
    }

    /**
     * Nube de polvo del salto corto (F4 M9, doc 16 §M9) en {@code (x, y)}
     * (casillas): ráfaga radial corta y baja — tierra levantada, no chispa.
     * Lo dispara {@code MatchEffects.onDash} desde el evento {@code
     * DASH_USED} (solo display: la posición real la manda el snapshot).
     */
    public void burstDash(float x, float y) {
        burst(x, y, KIND_DASH, 8, 0.8f, 2.2f, GRAVITY_DASH, 0.15f, 0.3f,
                0.05f, 0.11f, 2f * (float) Math.PI);
    }

    /**
     * Avanza el mundo de partículas: integrate, gravedad, rozamiento y
     * muerte de las que agotaron su vida.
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
                continue;
            }
            vy[i] += gravity[i] * step;
            float drag = Math.max(0f, 1f - DRAG * step);
            vx[i] *= drag;
            vy[i] *= drag;
            x[i] += vx[i] * step;
            y[i] += vy[i] * step;
        }
    }

    /** Mata todas las partículas (partida nueva / revancha). */
    public void reset() {
        java.util.Arrays.fill(alive, false);
        cursor = 0;
    }

    /** @return número de slots del pool (la vista itera {@code 0..size()}). */
    public int size() {
        return capacity;
    }

    /** @return true si el slot {@code i} tiene una partícula viva. */
    public boolean alive(int i) {
        return alive[i];
    }

    /** @return X de la partícula del slot {@code i} (casillas). */
    public float px(int i) {
        return x[i];
    }

    /** @return Y de la partícula del slot {@code i} (casillas, hacia abajo). */
    public float py(int i) {
        return y[i];
    }

    /** @return lado de la partícula en casillas (la vista multiplica por TILE_SIZE). */
    public float sizeTiles(int i) {
        return sizeTiles[i];
    }

    /** @return {@link #KIND_BLOCK}, {@link #KIND_SHOT}, {@link #KIND_IMPACT}, {@link #KIND_EXPLOSION} o {@link #KIND_DASH}. */
    public int kind(int i) {
        return kind[i];
    }

    /** @return opacidad restante en {@code [0, 1]} (vida normalizada). */
    public float alpha(int i) {
        return maxLife[i] <= 0f ? 0f : Math.max(0f, Math.min(1f, life[i] / maxLife[i]));
    }

    // ------------------------------------------------------------------
    // Ráfagos (comparten la mecánica de slot; cambia el cono de direcciones)
    // ------------------------------------------------------------------

    /** Ráfaga radial completa (2π). */
    private void burst(float x, float y, int kind, int count,
            float minSpeed, float maxSpeed, float gravity,
            float minLife, float maxLife, float minSize, float maxSize,
            float spread) {
        float base = 0f;
        for (int k = 0; k < count; k++) {
            float angle = base + rng.nextFloat() * spread;
            float speed = minSpeed + rng.nextFloat() * (maxSpeed - minSpeed);
            float life = minLife + rng.nextFloat() * (maxLife - minLife);
            float size = minSize + rng.nextFloat() * (maxSize - minSize);
            place(slot(), x, y, (float) Math.cos(angle) * speed,
                    (float) Math.sin(angle) * speed, gravity, life, size, kind);
        }
    }

    /** Ráfaga en cono alrededor de {@code baseAngle} (±{@code halfAngle} rad). */
    private void burstCone(float x, float y, int kind, int count,
            float baseAngle, float halfAngle,
            float minSpeed, float maxSpeed, float gravity,
            float minLife, float maxLife, float minSize, float maxSize) {
        for (int k = 0; k < count; k++) {
            float angle = baseAngle + (rng.nextFloat() * 2f - 1f) * halfAngle;
            float speed = minSpeed + rng.nextFloat() * (maxSpeed - minSpeed);
            float life = minLife + rng.nextFloat() * (maxLife - minLife);
            float size = minSize + rng.nextFloat() * (maxSize - minSize);
            place(slot(), x, y, (float) Math.cos(angle) * speed,
                    (float) Math.sin(angle) * speed, gravity, life, size, kind);
        }
    }

    /**
     * Elige un slot: el muerto más cercano al cursor; si el pool está lleno,
     * el slot del cursor (sobrescribe — cota dura de memoria).
     */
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

    private void place(int i, float x, float y, float vx, float vy,
            float gravity, float life, float size, int kind) {
        alive[i] = true;
        this.x[i] = x;
        this.y[i] = y;
        this.vx[i] = vx;
        this.vy[i] = vy;
        this.gravity[i] = gravity;
        this.life[i] = life;
        maxLife[i] = life;
        sizeTiles[i] = size;
        this.kind[i] = kind;
    }
}