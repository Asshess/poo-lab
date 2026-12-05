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

    // Respawn y bonus
    public static final float RESPAWN_SECONDS = 5f;
    public static final float SPAWN_INVULNERABLE_SECONDS = 2f;
    public static final float BONUS_DROP_CHANCE = 0.25f;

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
