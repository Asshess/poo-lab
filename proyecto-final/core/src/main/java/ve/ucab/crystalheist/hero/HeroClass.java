package ve.ucab.crystalheist.hero;

import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Clases de héroe del enunciado (RF-04) con sus stats de balance, que viven
 * en {@link GameConfig} (regla de oro 5: cero números mágicos). El enum solo
 * agrupa los valores; la construcción del héroe corresponde a
 * {@link HeroFactory}.
 */
public enum HeroClass {

    /** Tirador: rápido y frágil, disparo rápido perforante (RF-06a). */
    SHOOTER(GameConfig.SHOOTER_MAX_HP, GameConfig.SHOOTER_BASE_SPEED,
            GameConfig.SHOOTER_PRIMARY_DAMAGE, GameConfig.SHOOTER_FIRE_RATE,
            GameConfig.SHOOTER_ABILITY_COOLDOWN_SECONDS),
    /** Tanque: lento y resistente, escudo y embestida (RF-06b). */
    TANK(GameConfig.TANK_MAX_HP, GameConfig.TANK_BASE_SPEED,
            GameConfig.TANK_PRIMARY_DAMAGE, GameConfig.TANK_FIRE_RATE,
            GameConfig.TANK_ABILITY_COOLDOWN_SECONDS),
    /** Saboteador: coloca muros artificiales que alteran rutas (RF-06c). */
    SABOTEUR(GameConfig.SABOTEUR_MAX_HP, GameConfig.SABOTEUR_BASE_SPEED,
            GameConfig.SABOTEUR_PRIMARY_DAMAGE, GameConfig.SABOTEUR_FIRE_RATE,
            GameConfig.SABOTEUR_ABILITY_COOLDOWN_SECONDS);

    private final int maxHp;
    private final float baseSpeed;
    private final int primaryDamage;
    private final float fireRate;
    private final int abilityCooldownSeconds;

    HeroClass(int maxHp, float baseSpeed, int primaryDamage, float fireRate,
            int abilityCooldownSeconds) {
        this.maxHp = maxHp;
        this.baseSpeed = baseSpeed;
        this.primaryDamage = primaryDamage;
        this.fireRate = fireRate;
        this.abilityCooldownSeconds = abilityCooldownSeconds;
    }

    /** @return HP máximo de la clase. */
    public int maxHp() {
        return maxHp;
    }

    /** @return velocidad base en casillas/segundo. */
    public float baseSpeed() {
        return baseSpeed;
    }

    /** @return daño del disparo primario. */
    public int primaryDamage() {
        return primaryDamage;
    }

    /** @return cadencia de disparos por segundo. */
    public float fireRate() {
        return fireRate;
    }

    /** @return cooldown de la habilidad especial en segundos. */
    public int abilityCooldownSeconds() {
        return abilityCooldownSeconds;
    }
}
