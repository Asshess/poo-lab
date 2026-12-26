package ve.ucab.crystalheist.rules;

/**
 * Constantes de balance del juego. Un único lugar para ajustar jugando
 * (regla de oro 5: cero números mágicos fuera de aquí).
 *
 * <p>Los valores son los del enunciado, sección 4 de
 * {@code docs/plan/01-requisitos-y-reglas.md}. Las fórmulas puras
 * (velocidad con peso, radio de brillo, radio de detección) se exponen como
 * métodos estáticos para poder probarlas sin instanciar nada.</p>
 */
public final class GameConfig {

    private GameConfig() {
    }

    // Mundo y tiempo
    public static final int TILE_SIZE = 32;
    public static final int TICK_RATE = 30;
    public static final int SNAPSHOT_RATE = 20;
    public static final int MATCH_SECONDS = 8 * 60;
    public static final int FINAL_COUNTDOWN_SECONDS = 10;
    public static final int CRYSTALS_TO_WIN = 10;

    // Cristales, masa y brillo
    public static final float WEIGHT_COEFFICIENT = 0.15f;
    public static final float GLOW_BASE = 1.5f;
    public static final float GLOW_PER_CRYSTAL = 0.35f;
    public static final float DETECT_BASE = 4.0f;
    public static final float DETECT_PER_CRYSTAL = 0.5f;
    public static final float CRYSTAL_SPAWN_SECONDS = 6f;
    public static final int MAX_LOOSE_CRYSTALS = 8;
    /**
     * Dispersión (en casillas) de los cristales al nacer del Núcleo: la
     * posición es el centro de la casilla ± la mitad de este valor, para que
     * los cristales apilados se distingan (determinista con la semilla
     * inyectada).
     */
    public static final float CRYSTAL_SPAWN_SCATTER = 0.7f;

    // Respawn y bonus
    public static final float RESPAWN_SECONDS = 5f;
    public static final float SPAWN_INVULNERABLE_SECONDS = 2f;
    public static final float BONUS_DROP_CHANCE = 0.25f;

    // Héroe (AABB del personaje en casillas; el enunciado no fija tamaño)
    public static final float HERO_SIZE = 0.6f;

    // Bloques destructibles: impactos de daño 1 para romperlos (playtest)
    public static final int CRATE_HP = 3;

    // Clases de héroe (enunciado, sección 4.2)
    public static final int SHOOTER_MAX_HP = 90;
    public static final float SHOOTER_BASE_SPEED = 4.5f;
    public static final int SHOOTER_PRIMARY_DAMAGE = 10;
    public static final float SHOOTER_FIRE_RATE = 3f;
    public static final int SHOOTER_ABILITY_COOLDOWN_SECONDS = 6;

    public static final int TANK_MAX_HP = 140;
    public static final float TANK_BASE_SPEED = 3.4f;
    public static final int TANK_PRIMARY_DAMAGE = 8;
    public static final float TANK_FIRE_RATE = 2f;
    public static final int TANK_ABILITY_COOLDOWN_SECONDS = 9;

    public static final int SABOTEUR_MAX_HP = 100;
    public static final float SABOTEUR_BASE_SPEED = 4.0f;
    public static final int SABOTEUR_PRIMARY_DAMAGE = 10;
    public static final float SABOTEUR_FIRE_RATE = 2.5f;
    public static final int SABOTEUR_ABILITY_COOLDOWN_SECONDS = 10;

    // Proyectiles primarios (el enunciado no fija velocidad; balance en playtest)
    public static final float PROJECTILE_SPEED = 20f;
    public static final float PROJECTILE_SIZE = 0.18f;

    // Habilidad del Tirador (enunciado §4.2: atraviesa hasta 3 bloques, 30 daño)
    public static final int PIERCE_DAMAGE = 30;
    public static final int PIERCE_MAX_BLOCKS = 3;

    // Habilidad del Tanque (enunciado §4.2)
    public static final float SHIELD_DURATION_SECONDS = 2.5f;
    public static final int SHIELD_ABSORB = 60;
    public static final float CHARGE_DURATION_SECONDS = 0.6f;
    public static final float CHARGE_SPEED_MULT = 2.2f;

    // Habilidad del Saboteador (enunciado §4.2: hasta 3 trampas activas)
    public static final int MAX_ARTIFICIAL_WALLS = 3;

    // Mapas procedurales (plan 14; tolerancias medidas con mapgen_prototype.py)
    /** Tope de intentos del generador antes de caer al mapa de respaldo. */
    public static final int MAP_GENERATION_ATTEMPTS = 200;
    /** Diferencia máxima (pasos) de la distancia spawn → Núcleo entre jugadores (R3). */
    public static final int MAP_FAIRNESS_SPAWN_CORE = 2;
    /** Diferencia máxima (pasos) de la distancia Núcleo → zona entre jugadores (R4). */
    public static final int MAP_FAIRNESS_CORE_ZONE = 3;
    /** Fracción mínima de piso del mapa (R6). */
    public static final float MAP_FLOOR_MIN_RATIO = 0.55f;
    /** Fracción máxima de piso del mapa (R6). */
    public static final float MAP_FLOOR_MAX_RATIO = 0.85f;
    /** Distancia mínima (pasos) de un guardia a cualquier spawn (R8). */
    public static final int MAP_GUARD_MIN_SPAWN_DISTANCE = 9;
    /** Distancia mínima (pasos) de un guardia al Núcleo (R8). */
    public static final int MAP_GUARD_MIN_CORE_DISTANCE = 6;

    /**
     * Velocidad efectiva de un héroe con cristales en el inventario:
     * {@code base / (1 + coef * n)}. Con 10 cristales queda al 40 %.
     *
     * @param baseSpeed velocidad base en casillas/segundo
     * @param crystals cristales en el inventario (>= 0)
     * @return velocidad efectiva en casillas/segundo
     */
    public static float effectiveSpeed(float baseSpeed, int crystals) {
        return baseSpeed / (1f + WEIGHT_COEFFICIENT * crystals);
    }

    /**
     * Radio de brillo visible (en casillas) para un héroe con cristales en el
     * inventario: {@code 1.5 + 0.35 * n}. El brillo delata al jugador.
     *
     * @param crystals cristales en el inventario (>= 0)
     * @return radio de brillo en casillas
     */
    public static float glowRadius(int crystals) {
        return GLOW_BASE + GLOW_PER_CRYSTAL * crystals;
    }

    /**
     * Radio de detección de los guardias (en casillas) para un héroe con
     * cristales en el inventario: {@code 4.0 + 0.5 * n}.
     *
     * @param crystals cristales en el inventario (>= 0)
     * @return radio de detección en casillas
     */
    public static float detectRadius(int crystals) {
        return DETECT_BASE + DETECT_PER_CRYSTAL * crystals;
    }
}
