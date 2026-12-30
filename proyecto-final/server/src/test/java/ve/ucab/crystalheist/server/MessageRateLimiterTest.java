package ve.ucab.crystalheist.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests de {@link MessageRateLimiter} (doc 10, decisión 10): la ventana
 * deslizante de 1 s acepta exactamente el límite y libera huecos cuando
 * los mensajes envejecen.
 */
class MessageRateLimiterTest {

    @Test
    void aceptaExactamenteElLimiteEnUnaVentana() {
        FakeClock clock = new FakeClock();
        MessageRateLimiter limiter = new MessageRateLimiter(clock, 5);

        for (int i = 0; i < 5; i++) {
            assertTrue(limiter.accept(), "el mensaje " + (i + 1) + " debe estar dentro del límite");
        }
        // El 6º en la misma ventana excede el límite.
        assertFalse(limiter.accept());
        assertEquals(5, limiter.pending());
    }

    @Test
    void laVentanaDeslizaCuandoLosMensajesEnvejecen() {
        FakeClock clock = new FakeClock();
        MessageRateLimiter limiter = new MessageRateLimiter(clock, 5);

        // Cinco mensajes repartidos en el primer segundo (t = 0, 200, 400, 600, 800).
        for (int t = 0; t <= 800; t += 200) {
            if (t > 0) {
                clock.advance(200);
            }
            assertTrue(limiter.accept());
        }
        // A los 999 ms el más viejo (t=0) aún no cumple el segundo: la ventana sigue llena.
        clock.advance(199);
        assertFalse(limiter.accept());
        // Al cumplir 1000 ms desde el primer mensaje, se libera exactamente uno.
        clock.advance(1);
        assertTrue(limiter.accept());
        // Y el siguiente vuelve a exceder el límite.
        assertFalse(limiter.accept());
    }

    @Test
    void limiteCeroSeRechaza() {
        assertThrows(IllegalArgumentException.class,
                () -> new MessageRateLimiter(new FakeClock(), 0));
    }
}
