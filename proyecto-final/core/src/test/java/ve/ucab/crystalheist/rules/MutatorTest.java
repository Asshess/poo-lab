package ve.ucab.crystalheist.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Tests de {@link Mutator} (F4 fase 5, doc 16 §M3): los modificadores de cada
 * mutador y la opción «Aleatorio», que debe dar {@link Mutator#NONE} el 40 %
 * de las veces (para que la experiencia base siga siendo la principal) con
 * semilla fija y distribución verificable.
 */
class MutatorTest {

    private static final float DELTA = 1e-4f;

    // Modificadores de cada mutador (caso que lo viola: un modificador con el
    // valor equivocado).

    @Test
    void noneTieneTodosLosMultiplicadoresAUno() {
        Mutator m = Mutator.NONE;
        assertEquals(1f, m.speedMul(), DELTA);
        assertEquals(1f, m.weightMul(), DELTA);
        assertEquals(1f, m.cooldownMul(), DELTA);
        assertEquals(1f, m.crystalSpawnMul(), DELTA);
        assertEquals(1f, m.maxLooseMul(), DELTA);
        assertEquals(1f, m.matchSecondsMul(), DELTA);
        assertEquals(1f, m.visionMul(), DELTA);
        assertEquals(1f, m.glowMul(), DELTA);
        assertEquals(1f, m.noiseMul(), DELTA);
    }

    @Test
    void cadaMutadorCambiaSoloSusMultiplicadores() {
        assertEquals(0.6f, Mutator.APAGON.glowMul(), DELTA);
        assertEquals(1f, Mutator.APAGON.speedMul(), DELTA);

        assertEquals(0.5f, Mutator.FRENESI.crystalSpawnMul(), DELTA);
        assertEquals(1.5f, Mutator.FRENESI.maxLooseMul(), DELTA);
        assertEquals(0.75f, Mutator.FRENESI.matchSecondsMul(), DELTA);

        assertEquals(1.5f, Mutator.PLOMO.weightMul(), DELTA);
        assertEquals(1f, Mutator.PLOMO.speedMul(), DELTA);

        assertEquals(0.5f, Mutator.OIDO_FINE.visionMul(), DELTA);
        assertEquals(2f, Mutator.OIDO_FINE.noiseMul(), DELTA);

        assertEquals(1.2f, Mutator.TURBO.speedMul(), DELTA);
        assertEquals(0.8f, Mutator.TURBO.cooldownMul(), DELTA);
    }

    // «Aleatorio»: NONE el 40 % (caso que lo viola: una probabilidad muy
    // distinta a la fijada, o un mutador fuera del enum).

    @Test
    void aleatorioDaNoneElCuarentaPorCiento() {
        Random rng = new Random(42L); // semilla fija: distribución determinista
        int muestras = 20_000;
        int none = 0;
        for (int i = 0; i < muestras; i++) {
            if (Mutator.randomPick(rng) == Mutator.NONE) {
                none++;
            }
        }
        double fraccion = (double) none / muestras;
        assertTrue(fraccion > 0.37 && fraccion < 0.43,
                "«Aleatorio» debe dar NONE ~40 % de las veces, dio " + (fraccion * 100) + " %");
    }

    @Test
    void aleatorioCubreTodosLosMutadoresYNuncaDevuelveNulo() {
        Random rng = new Random(7L);
        boolean[] visto = new boolean[Mutator.values().length];
        for (int i = 0; i < 20_000; i++) {
            Mutator m = Mutator.randomPick(rng);
            assertNotNull(m, "randomPick nunca debe devolver null");
            visto[m.ordinal()] = true;
        }
        for (Mutator m : Mutator.values()) {
            assertTrue(visto[m.ordinal()],
                    "con 20000 muestras todo mutador debería salir al menos una vez: " + m);
        }
    }

    @Test
    void randomPickRechazaRngNulo() {
        assertThrows(NullPointerException.class, () -> Mutator.randomPick(null));
    }
}