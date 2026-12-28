package ve.ucab.crystalheist.rules;

/**
 * Valores de balance finales de una partida, ya multiplicados por el mutador
 * (patrón Strategy, doc 16 §M3): el {@code World} y sus subsistemas leen este
 * objeto inyectado en vez de {@link GameConfig} directo, así cambiar de
 * mutador es cambiar este objeto y nada más. Con {@link Mutator#NONE} todos
 * los valores son idénticos a {@code GameConfig} (test de equivalencia).
 *
 * <p><b>Alcance deliberado:</b> {@code MatchRules} cubre los valores que
 * <b>cambian con el mutador</b>. El resto del balance —daño de trampas,
 * escalado de guardias, probabilidad de drop, tamaños de hitbox— no lo toca
 * ningún mutador, así que sigue viviendo en {@link GameConfig}: moverlo aquí
 * sería una abstracción especulativa ({@code AGENTS.md}: «no agregues capas ni
 * abstracciones por si acaso»). Los multiplicadores ({@code *Mul}) se aplican
 * en el punto de uso porque su base varía (la velocidad por clase, el brillo
 * por cristales); los valores absolutos ya vienen resultos aquí.</p>
 *
 * @param speedMul multiplicador de la velocidad base por clase
 *                 ({@link Mutator#TURBO} → 1.2)
 * @param weightMul multiplicador del coeficiente de peso
 *                 ({@link Mutator#PLOMO} → 1.5)
 * @param cooldownMul multiplicador de la cadencia de disparo y los cooldowns
 *                 ({@link Mutator#TURBO} → 0.8)
 * @param crystalSpawnSeconds segundos entre cristales del Núcleo
 *                 ({@link Mutator#FRENESI} → 3)
 * @param maxLooseCrystals tope de cristales sueltos en el mapa
 *                 ({@link Mutator#FRENESI} → 12)
 * @param matchSeconds duración de la partida en segundos
 *                 ({@link Mutator#FRENESI} → 360)
 * @param guardVisionRange alcance del cono de visión de los guardias
 *                 ({@link Mutator#OIDO_FINE} → 2.5)
 * @param glowMul multiplicador del radio de brillo de los jugadores
 *                 ({@link Mutator#APAGON} → 0.6)
 * @param noiseMul multiplicador del radio de ruido (M1;
 *                 {@link Mutator#OIDO_FINE} → 2)
 */
public record MatchRules(float speedMul, float weightMul, float cooldownMul,
                         float crystalSpawnSeconds, int maxLooseCrystals, int matchSeconds,
                         float guardVisionRange, float glowMul, float noiseMul) {

    /**
     * Calcula las reglas finales de un mutador: {@link GameConfig} × sus
     * modificadores. Con {@link Mutator#NONE} reproduce {@code GameConfig}
     * exactamente (los multiplicadores valen 1 y los absolutos se conservan).
     *
     * @param mutator el mutador elegido (no nulo)
     * @return las reglas de balance de la partida
     */
    public static MatchRules of(Mutator mutator) {
        if (mutator == null) {
            throw new NullPointerException("mutator no puede ser null");
        }
        return new MatchRules(
                mutator.speedMul(),
                mutator.weightMul(),
                mutator.cooldownMul(),
                GameConfig.CRYSTAL_SPAWN_SECONDS * mutator.crystalSpawnMul(),
                Math.round(GameConfig.MAX_LOOSE_CRYSTALS * mutator.maxLooseMul()),
                Math.round(GameConfig.MATCH_SECONDS * mutator.matchSecondsMul()),
                GameConfig.GUARD_VISION_RANGE * mutator.visionMul(),
                mutator.glowMul(),
                mutator.noiseMul());
    }
}