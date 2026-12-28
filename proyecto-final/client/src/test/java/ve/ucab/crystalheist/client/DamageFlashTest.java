package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests del destello blanco de daño (F4 fase 2, S1): al activarse vale el
 * pico, decae linealmente a 0 en {@value DamageFlash#FLASH_SECONDS} s,
 * re-dispararlo reinicia la cuenta y {@code reset} lo apaga.
 */
class DamageFlashTest {

    private static final float EPS = 1e-6f;

    @Test
    void alActivarseValeElPico() {
        DamageFlash flash = new DamageFlash();
        flash.trigger();
        assertTrue(flash.active());
        assertEquals(DamageFlash.PEAK_ALPHA, flash.alpha(), EPS);
    }

    @Test
    void decaeLinealmenteAHastaCero() {
        DamageFlash flash = new DamageFlash();
        flash.trigger();
        flash.update(DamageFlash.FLASH_SECONDS / 2f);
        assertEquals(DamageFlash.PEAK_ALPHA / 2f, flash.alpha(), EPS);
        flash.update(DamageFlash.FLASH_SECONDS); // de más
        assertEquals(0f, flash.alpha(), EPS);
        assertFalse(flash.active(), "agotado: inactivo");
    }

    @Test
    void redispararloReiniciaLaCuenta() {
        DamageFlash flash = new DamageFlash();
        flash.trigger();
        flash.update(DamageFlash.FLASH_SECONDS * 0.9f);
        assertTrue(flash.alpha() < DamageFlash.PEAK_ALPHA * 0.2f,
                "casi apagado antes del re-disparo");
        flash.trigger(); // golpe encadenado: vuelve al pico
        assertEquals(DamageFlash.PEAK_ALPHA, flash.alpha(), EPS);
    }

    @Test
    void inactivoValeCeroYSuUpdateNoHaceNada() {
        DamageFlash flash = new DamageFlash();
        assertEquals(0f, flash.alpha(), EPS);
        assertFalse(flash.active());
        flash.update(1f);
        assertEquals(0f, flash.alpha(), EPS);
    }

    @Test
    void dtNegativoNoEnvece() {
        DamageFlash flash = new DamageFlash();
        flash.trigger();
        flash.update(-1f);
        assertEquals(DamageFlash.PEAK_ALPHA, flash.alpha(), EPS);
    }

    @Test
    void resetLoApaga() {
        DamageFlash flash = new DamageFlash();
        flash.trigger();
        flash.reset();
        assertEquals(0f, flash.alpha(), EPS);
        assertFalse(flash.active());
    }
}