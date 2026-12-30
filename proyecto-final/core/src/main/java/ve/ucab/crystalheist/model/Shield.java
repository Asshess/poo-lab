package ve.ucab.crystalheist.model;

/**
 * Escudo temporal (RF-06b): absorbe daño de un montón limitado durante un
 * tiempo limitado. Lo aplica la {@link ve.ucab.crystalheist.model.Character}
 * dentro de su única puerta de daño.
 */
public final class Shield {

    private final int absorbCapacity;
    private int absorbLeft;
    private float secondsLeft;

    /**
     * @param absorbCapacity puntos de daño que puede absorber en total
     * @param durationSeconds duración del escudo en segundos
     */
    public Shield(int absorbCapacity, float durationSeconds) {
        if (absorbCapacity < 1) {
            throw new IllegalArgumentException("el escudo debe absorber al menos 1: " + absorbCapacity);
        }
        if (durationSeconds <= 0f) {
            throw new IllegalArgumentException("la duración debe ser > 0: " + durationSeconds);
        }
        this.absorbCapacity = absorbCapacity;
        this.absorbLeft = absorbCapacity;
        this.secondsLeft = durationSeconds;
    }

    /** @return true si el escudo sigue activo (tiene tiempo y capacidad). */
    public boolean isActive() {
        return secondsLeft > 0f && absorbLeft > 0;
    }

    /**
     * Absorbe lo que pueda del daño.
     *
     * @param damage puntos de daño recibidos (&ge; 0)
     * @return cuántos puntos absorbió (el resto va al HP)
     */
    public int absorb(int damage) {
        if (damage < 0) {
            throw new IllegalArgumentException("el daño no puede ser negativo: " + damage);
        }
        if (!isActive()) {
            return 0;
        }
        int absorbed = Math.min(absorbLeft, damage);
        absorbLeft -= absorbed;
        return absorbed;
    }

    /**
     * Avanza el reloj del escudo.
     *
     * @param dt segundos
     */
    public void tick(float dt) {
        secondsLeft = Math.max(0f, secondsLeft - dt);
    }

    /** @return capacidad total de absorción. */
    public int absorbCapacity() {
        return absorbCapacity;
    }

    /** @return absorción restante. */
    public int absorbLeft() {
        return absorbLeft;
    }

    /** @return segundos restantes. */
    public float secondsLeft() {
        return secondsLeft;
    }
}
