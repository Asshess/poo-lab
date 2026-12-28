package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests de la barra de vida con retraso (F4 fase 2, S6): al bajar el
 * objetivo la copia espera {@value HpBarTrail#DELAY_SECONDS} s y luego desciende
 * a {@value HpBarTrail#SPEED} fracciones/s; al subir (curación/respawn) sube
 * al instante; los objetivos fuera de [0, 1] se aplastan.
 */
class HpBarTrailTest {

    private static final float EPS = 1e-6f;

    @Test
    void empiezaLlena() {
        HpBarTrail bar = new HpBarTrail();
        assertEquals(1f, bar.fraction(), EPS);
    }

    @Test
    void elDanoEsperaSuRetrasoYLuegoCae() {
        HpBarTrail bar = new HpBarTrail();
        bar.setTarget(0.5f); // golpe: de 1.0 a 0.5
        // Durante la espera la copia no se mueve.
        bar.update(HpBarTrail.DELAY_SECONDS - 0.01f);
        assertEquals(1f, bar.fraction(), EPS, "la copia espera antes de bajar");
        // Terminada la espera, cae a SPEED fracciones/s.
        bar.update(0.01f);
        assertEquals(1f, bar.fraction(), EPS, "el fotograma de fin de espera apenas mueve");
        bar.update(0.5f);
        float esperada = Math.max(0.5f, 1f - HpBarTrail.SPEED * 0.5f);
        assertEquals(esperada, bar.fraction(), EPS);
        // Hasta tocar el objetivo y quedarse ahí.
        bar.update(10f);
        assertEquals(0.5f, bar.fraction(), EPS, "la copia no baja del objetivo");
    }

    @Test
    void laCuracionSubeAlInstante() {
        HpBarTrail bar = new HpBarTrail();
        bar.setTarget(0.5f);
        bar.update(HpBarTrail.DELAY_SECONDS + 0.2f); // ya cayó un poco
        assertTrue(bar.fraction() < 1f);
        bar.setTarget(1f); // curación/respawn
        assertEquals(1f, bar.fraction(), EPS, "la copia sube al instante al curar");
    }

    @Test
    void unDanoNuevoRefrescaLaEspera() {
        HpBarTrail bar = new HpBarTrail();
        bar.setTarget(0.8f);
        bar.update(HpBarTrail.DELAY_SECONDS + 0.1f); // cayó hasta ~0.74
        float antes = bar.fraction();
        bar.setTarget(0.4f); // golpe más fuerte durante la caída
        bar.update(0.01f);
        assertEquals(antes, bar.fraction(), EPS,
                "un daño nuevo reinicia la espera antes de seguir cayendo");
    }

    @Test
    void elObjetivoSeAplastaAZeroOne() {
        HpBarTrail bar = new HpBarTrail();
        bar.setTarget(-3f);
        bar.update(HpBarTrail.DELAY_SECONDS + 10f);
        assertEquals(0f, bar.fraction(), EPS, "HP negativo: la barra queda en 0");
        bar.setTarget(7f);
        assertEquals(1f, bar.fraction(), EPS, "HP por encima del máximo: sube al instante");
    }

    @Test
    void objetivoRepetidoNoRefrescaLaEspera() {
        HpBarTrail bar = new HpBarTrail();
        bar.setTarget(0.5f);
        bar.update(HpBarTrail.DELAY_SECONDS * 0.9f);
        bar.setTarget(0.5f); // mismo HP cada fotograma: no reinicia la espera
        bar.update(HpBarTrail.DELAY_SECONDS * 0.2f);
        assertTrue(bar.fraction() < 1f,
                "la espera no se reinicia con el mismo objetivo (ya cayó)");
    }

    @Test
    void dtNegativoNoEnvece() {
        HpBarTrail bar = new HpBarTrail();
        bar.setTarget(0.5f);
        bar.update(-1f);
        assertEquals(1f, bar.fraction(), EPS);
    }

    @Test
    void resetVuelveALleno() {
        HpBarTrail bar = new HpBarTrail();
        bar.setTarget(0.2f);
        bar.update(10f);
        bar.reset();
        assertEquals(1f, bar.fraction(), EPS);
    }
}