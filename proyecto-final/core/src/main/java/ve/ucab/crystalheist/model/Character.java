package ve.ucab.crystalheist.model;

/**
 * Entidad con vida y movimiento (doc 02, sección 3): héroes y guardias.
 * El encapsulamiento garantiza que el HP nunca quede negativo y que solo
 * cambie a través de {@link #takeDamage}.
 */
public abstract class Character extends Entity {

    private final int maxHp;
    private final float baseSpeed;
    private int hp;
    private Shield shield;
    /** Segundos de invulnerabilidad restantes (decrecen con el tick, reloj inyectado). */
    private float invulnerableSecondsLeft;

    protected Character(int id, Vec2 position, int maxHp, float baseSpeed) {
        super(id, position);
        if (maxHp < 1) {
            throw new IllegalArgumentException("el HP máximo debe ser >= 1: " + maxHp);
        }
        this.maxHp = maxHp;
        this.baseSpeed = baseSpeed;
        this.hp = maxHp;
    }

    /** @return HP máximo de la clase. */
    public int maxHp() {
        return maxHp;
    }

    /** @return HP actual (0..maxHp). */
    public int hp() {
        return hp;
    }

    /** @return velocidad base en casillas/segundo (sin factores de peso). */
    public float baseSpeed() {
        return baseSpeed;
    }

    /** @return true si el personaje sigue vivo. */
    public boolean isAlive() {
        return hp > 0;
    }

    /**
     * Aplica daño al personaje (regla de oro 5: única puerta de entrada del
     * daño). Si hay un {@link Shield} activo, el escudo absorbe primero y el
     * resto va al HP; el HP nunca baja de 0. Un personaje
     * {@link #isInvulnerable() invulnerable} ignora el daño por completo
     * (RF-17: invulnerabilidad de spawn; fase 3: los 0,5 s posteriores a un
     * golpe de guardia).
     *
     * @param damage puntos de daño (&ge; 0)
     * @return true si este daño mató al personaje
     */
    public boolean takeDamage(int damage) {
        if (damage < 0) {
            throw new IllegalArgumentException("el daño no puede ser negativo: " + damage);
        }
        if (!isAlive() || isInvulnerable()) {
            return false;
        }
        int pending = damage;
        if (shield != null) {
            pending -= shield.absorb(damage);
        }
        if (pending > 0) {
            hp = Math.max(0, hp - pending);
        }
        return hp == 0;
    }

    /** @return true si el personaje está invulnerable (ignora el daño). */
    public boolean isInvulnerable() {
        return invulnerableSecondsLeft > 0f;
    }

    /**
     * Otorga invulnerabilidad durante {@code seconds} segundos (se suma a la
     * restante, no la pisca hacia abajo). Lo usa el respawn del {@link ve.ucab.crystalheist.World}
     * (RF-17) y, en la fase 3, el golpe de guardia.
     *
     * @param seconds duración en segundos (&ge; 0)
     */
    public void setInvulnerable(float seconds) {
        this.invulnerableSecondsLeft = Math.max(invulnerableSecondsLeft, seconds);
    }

    /**
     * Restaura el HP al máximo y quita el escudo activo (lo usa el respawn
     * tras la muerte, RF-17).
     */
    public void restore() {
        hp = maxHp;
        shield = null;
    }

    /**
     * Cura HP hasta el máximo (Poción de Salud, RF-19). Un héroe muerto no
     * se cura: el {@code World} solo reparte bonus a héroes vivos, y la
     * guarda evita dejar un estado incoherente (HP > 0 con muerto).
     *
     * @param amount HP a curar (&ge; 0; se recorta al máximo)
     */
    public void heal(int amount) {
        if (amount <= 0 || hp <= 0) {
            return;
        }
        hp = Math.min(maxHp, hp + amount);
    }

    /** @return el escudo activo, o {@code null} si no hay. */
    public Shield shield() {
        return shield;
    }

    /**
     * Instala un escudo temporal (la habilidad del Tanque) o lo quita con
     * {@code null}.
     */
    public void setShield(Shield shield) {
        this.shield = shield;
    }

    /**
     * Avanza los temporizadores del personaje un tick (escudo e
     * invulnerabilidad). Lo llama el {@code World} en el paso 2 de
     * {@code tick} (doc 02 §8).
     *
     * @param dt duración del tick en segundos
     */
    public void tickTimers(float dt) {
        if (shield != null) {
            shield.tick(dt);
            if (!shield.isActive()) {
                shield = null;
            }
        }
        invulnerableSecondsLeft = Math.max(0f, invulnerableSecondsLeft - dt);
    }
}
