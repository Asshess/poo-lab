package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests del rebote del signo de alerta (F4 fase 2, S9): inactivo vale 0; al
 * dispararse salta una parábola con pico {@value AlertBounce#HOP_HEIGHT_PX}
 * px en la mitad y termina en 0; re-dispararlo reinicia la cuenta y
 * {@code reset} lo apaga.
 */
class AlertBounceTest {

    private static final float EPS = 1e-6f;

    @Test
    void inactivoNoSalta() {
        AlertBounce bounce = new AlertBounce();
        assertFalse(bounce.active());
        assertEquals(0f, bounce.offsetY(), EPS);
        bounce.update(1f); // envejecer sin disparo no hace nada
        assertEquals(0f, bounce.offsetY(), EPS);
    }

    @Test
    void elSaltoEsUnaParabolaConPicoEnLaMitad() {
        AlertBounce bounce = new AlertBounce();
        bounce.trigger();
        assertTrue(bounce.active());
        assertEquals(0f, bounce.offsetY(), EPS, "en el disparo, el signo está en su sitio");
        bounce.update(AlertBounce.DURATION_SECONDS / 2f);
        assertEquals(AlertBounce.HOP_HEIGHT_PX, bounce.offsetY(), EPS,
                "pico de la parábola en la mitad del rebote");
        bounce.update(AlertBounce.DURATION_SECONDS / 2f);
        assertFalse(bounce.active(), "agotado: el rebote terminó");
        assertEquals(0f, bounce.offsetY(), EPS, "el signo vuelve a su sitio");
    }

    @Test
    void elDesplazamientoEsSiempreNoNegativo() {
        AlertBounce bounce = new AlertBounce();
        bounce.trigger();
        for (float t = 0f; t <= AlertBounce.DURATION_SECONDS; t += 0.02f) {
            bounce.update(0.02f);
            assertTrue(bounce.offsetY() >= 0f, "el signo solo salta hacia arriba");
            assertTrue(bounce.offsetY() <= AlertBounce.HOP_HEIGHT_PX + EPS,
                    "nunca supera la altura del salto");
        }
    }

    @Test
    void redispararloReiniciaLaCuenta() {
        AlertBounce bounce = new AlertBounce();
        bounce.trigger();
        bounce.update(AlertBounce.DURATION_SECONDS * 0.8f);
        bounce.trigger(); // nueva transición: rebote completo otra vez
        assertTrue(bounce.active());
        bounce.update(AlertBounce.DURATION_SECONDS / 2f);
        assertEquals(AlertBounce.HOP_HEIGHT_PX, bounce.offsetY(), EPS);
    }

    @Test
    void dtNegativoNoEnvece() {
        AlertBounce bounce = new AlertBounce();
        bounce.trigger();
        bounce.update(-1f);
        assertTrue(bounce.active());
        assertEquals(0f, bounce.offsetY(), EPS);
    }

    @Test
    void resetLoApaga() {
        AlertBounce bounce = new AlertBounce();
        bounce.trigger();
        bounce.update(0.1f);
        bounce.reset();
        assertFalse(bounce.active());
        assertEquals(0f, bounce.offsetY(), EPS);
    }
}