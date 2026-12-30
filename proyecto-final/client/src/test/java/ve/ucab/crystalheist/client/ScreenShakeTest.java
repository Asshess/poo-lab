package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests de la sacudida de cámara (F4 fase 2, S2): el trauma se apila y se
 * aplasta a [0, 1], decae de forma lineal, el offset respeta la curva
 * trauma² (acotado por {@code MAX_OFFSET_PX × trauma²}), es determinista
 * con semilla fija y {@code reset} lo limpia.
 */
class ScreenShakeTest {

    private static final float EPS = 1e-6f;

    @Test
    void elTraumaSeApilaYSeAplastaAUna() {
        ScreenShake shake = new ScreenShake(1);
        shake.addTrauma(0.6f);
        assertEquals(0.6f, shake.trauma(), EPS);
        shake.addTrauma(0.3f);
        assertEquals(0.9f, shake.trauma(), EPS);
        shake.addTrauma(0.5f);
        assertEquals(1f, shake.trauma(), EPS, "el trauma no puede pasar de 1");
    }

    @Test
    void elTraumaNegativoSeIgnora() {
        ScreenShake shake = new ScreenShake(1);
        shake.addTrauma(0.4f);
        shake.addTrauma(-2f);
        assertEquals(0.4f, shake.trauma(), EPS, "sumar trauma negativo no resta");
    }

    @Test
    void sinTraumaElOffsetEsCero() {
        ScreenShake shake = new ScreenShake(7);
        shake.update(0.016f);
        assertEquals(0f, shake.offsetX(), EPS);
        assertEquals(0f, shake.offsetY(), EPS);
    }

    @Test
    void elOffsetRespetaLaCurvaTraumaAlCuadrado() {
        // Con trauma t, |offset| ≤ MAX_OFFSET_PX × t² en cada eje (el ruido
        // está en [-1, 1]); se recorre toda la rampa con una semilla fija.
        ScreenShake shake = new ScreenShake(42);
        for (float t = 0.1f; t <= 1.0f; t += 0.1f) {
            shake.reset();
            shake.addTrauma(t);
            for (int k = 0; k < 50; k++) {
                shake.update(0.001f); // el decaimiento es despreciable aquí
                float limite = ScreenShake.MAX_OFFSET_PX * t * t + EPS;
                assertTrue(Math.abs(shake.offsetX()) <= limite,
                        "offsetX fuera de la curva trauma² en t=" + t);
                assertTrue(Math.abs(shake.offsetY()) <= limite,
                        "offsetY fuera de la curva trauma² en t=" + t);
            }
        }
    }

    @Test
    void elTraumaDecaeLinealmenteConElTiempo() {
        ScreenShake shake = new ScreenShake(3);
        shake.addTrauma(0.9f);
        shake.update(0.5f);
        assertEquals(0.9f - 0.5f * ScreenShake.DECAY_PER_SECOND, shake.trauma(), EPS);
        shake.update(10f); // de más: se queda en 0, nunca negativo
        assertEquals(0f, shake.trauma(), EPS);
        assertEquals(0f, shake.offsetX(), EPS);
        assertEquals(0f, shake.offsetY(), EPS);
    }

    @Test
    void dtNegativoNoAumentaElTrauma() {
        ScreenShake shake = new ScreenShake(3);
        shake.addTrauma(0.5f);
        shake.update(-1f);
        assertEquals(0.5f, shake.trauma(), EPS);
    }

    @Test
    void conLaMismaSemillaLaSecuenciaEsIdentica() {
        ScreenShake a = new ScreenShake(99);
        ScreenShake b = new ScreenShake(99);
        a.addTrauma(0.7f);
        b.addTrauma(0.7f);
        for (int k = 0; k < 20; k++) {
            a.update(0.016f);
            b.update(0.016f);
            assertEquals(a.offsetX(), b.offsetX(), EPS, "ruido distinto con la misma semilla");
            assertEquals(a.offsetY(), b.offsetY(), EPS);
        }
    }

    @Test
    void resetLimpiaTraumaYOffset() {
        ScreenShake shake = new ScreenShake(5);
        shake.addTrauma(1f);
        shake.update(0.016f);
        shake.reset();
        assertEquals(0f, shake.trauma(), EPS);
        assertEquals(0f, shake.offsetX(), EPS);
        assertEquals(0f, shake.offsetY(), EPS);
    }

    @Test
    void elOffsetNuncaSuperaElMaximo() {
        ScreenShake shake = new ScreenShake(11);
        shake.addTrauma(1f);
        for (int k = 0; k < 200; k++) {
            shake.update(0.0005f);
            assertTrue(Math.abs(shake.offsetX()) <= ScreenShake.MAX_OFFSET_PX + EPS);
            assertTrue(Math.abs(shake.offsetY()) <= ScreenShake.MAX_OFFSET_PX + EPS);
        }
    }
}