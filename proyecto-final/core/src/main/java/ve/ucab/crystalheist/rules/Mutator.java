package ve.ucab.crystalheist.rules;

import java.util.Random;

/**
 * Mutadores de la partida (M3, doc 16 §M3): un modificador global que cambia
 * números base para generar variedad barata. El anfitrión elige uno en el
 * lobby o deja «Aleatorio» ({@link #randomPick(Random)}: {@link #NONE} el 40 %
 * de las veces, para que la experiencia base siga siendo la principal). Cada
 * mutador se traduce en un {@link MatchRules} ya calculado
 * ({@link MatchRules#of(Mutator)}); el {@code World} y sus subsistemas solo
 * leen ese objeto (patrón Strategy, doc 16 §M3).
 *
 * <p>Los modificadores son multiplicadores sobre {@link GameConfig} —salvo los
 * valores absolutos que resuelve {@code MatchRules.of}— y con {@link #NONE}
 * todos valen 1, de modo que el resultado reproduce {@code GameConfig} (test
 * de equivalencia). El nombre de cada constante sigue la convención del
 * proyecto (enums de dominio en mayúsculas, como {@code MapStyle} o
 * {@code GameMode}).</p>
 */
public enum Mutator {

    /** Sin mutador: las reglas normales del PDF. */
    NONE(1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f),

    /**
     * Apagón: el radio de luz de los jugadores baja al 60 %; fuera de él solo
     * se ven los rivales que llevan brillo (doc 16 §M3).
     */
    APAGON(1f, 1f, 1f, 1f, 1f, 1f, 1f, 0.6f, 1f),

    /**
     * Frenesí: cristales cada 3 s, más sueltos a la vez y una partida de 6
     * min (doc 16 §M3).
     */
    FRENESI(1f, 1f, 1f, 0.5f, 1.5f, 0.75f, 1f, 1f, 1f),

    /** Plomo: el peso pesa 50 % más (doc 16 §M3). */
    PLOMO(1f, 1.5f, 1f, 1f, 1f, 1f, 1f, 1f, 1f),

    /**
     * Oído fino: los guardias ven la mitad pero oyen el doble. Depende de M1
     * (el flag {@code noise}); sin M1 el multiplicador de ruido no se aplica
     * (doc 16 §M3 y §8: ninguna mecánica depende de otra para tener sentido).
     */
    OIDO_FINE(1f, 1f, 1f, 1f, 1f, 1f, 0.5f, 1f, 2f),

    /** Turbo: velocidad base +20 % y cooldowns −20 % (doc 16 §M3). */
    TURBO(1.2f, 1f, 0.8f, 1f, 1f, 1f, 1f, 1f, 1f);

    /**
     * Probabilidad de {@link #NONE} al elegir «Aleatorio» (doc 16 §M3: 40 %,
     * «para que la experiencia base siga siendo la principal»).
     */
    static final float NONE_CHANCE = 0.4f;

    private final float speedMul;
    private final float weightMul;
    private final float cooldownMul;
    private final float crystalSpawnMul;
    private final float maxLooseMul;
    private final float matchSecondsMul;
    private final float visionMul;
    private final float glowMul;
    private final float noiseMul;

    Mutator(float speedMul, float weightMul, float cooldownMul, float crystalSpawnMul,
            float maxLooseMul, float matchSecondsMul, float visionMul, float glowMul,
            float noiseMul) {
        this.speedMul = speedMul;
        this.weightMul = weightMul;
        this.cooldownMul = cooldownMul;
        this.crystalSpawnMul = crystalSpawnMul;
        this.maxLooseMul = maxLooseMul;
        this.matchSecondsMul = matchSecondsMul;
        this.visionMul = visionMul;
        this.glowMul = glowMul;
        this.noiseMul = noiseMul;
    }

    /** @return multiplicador de la velocidad base por clase. */
    public float speedMul() {
        return speedMul;
    }

    /** @return multiplicador del coeficiente de peso. */
    public float weightMul() {
        return weightMul;
    }

    /** @return multiplicador de la cadencia de disparo y los cooldowns. */
    public float cooldownMul() {
        return cooldownMul;
    }

    /** @return multiplicador del periodo de aparición de cristales del Núcleo. */
    public float crystalSpawnMul() {
        return crystalSpawnMul;
    }

    /** @return multiplicador del tope de cristales sueltos. */
    public float maxLooseMul() {
        return maxLooseMul;
    }

    /** @return multiplicador de la duración de la partida. */
    public float matchSecondsMul() {
        return matchSecondsMul;
    }

    /** @return multiplicador del alcance del cono de visión de los guardias. */
    public float visionMul() {
        return visionMul;
    }

    /** @return multiplicador del radio de brillo de los jugadores. */
    public float glowMul() {
        return glowMul;
    }

    /** @return multiplicador del radio de ruido (M1). */
    public float noiseMul() {
        return noiseMul;
    }

    /**
     * Elige un mutador al azar para la opción «Aleatorio» del lobby (doc 16
     * §M3): {@link #NONE} con probabilidad {@link #NONE_CHANCE} (40 %) y el
     * resto repartido en partes iguales entre los demás mutadores.
     *
     * <p>Determinismo (regla de oro 4): el azar es el {@link Random}
     * inyectado (la semilla de la sala), nunca {@code Math.random()}.</p>
     *
     * @param rng generador inyectado (no nulo)
     * @return el mutador elegido
     */
    public static Mutator randomPick(Random rng) {
        if (rng == null) {
            throw new NullPointerException("rng no puede ser null");
        }
        float roll = rng.nextFloat();
        if (roll < NONE_CHANCE) {
            return NONE;
        }
        // NONE se declara primero, así que values()[1..] es el pool del
        // «Aleatorio»; el 60 % restante se proyecta a [0, 1) y se reparte en
        // partes iguales entre ellos.
        Mutator[] all = values();
        int poolSize = all.length - 1;
        float t = (roll - NONE_CHANCE) / (1f - NONE_CHANCE);
        int idx = 1 + (int) (t * poolSize);
        if (idx >= all.length) {
            idx = all.length - 1; // red de seguridad por redondeo
        }
        return all[idx];
    }
}