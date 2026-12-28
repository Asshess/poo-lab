package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests de la viñeta roja y los pulsos (F4 fase 2, A11/S7): la opacidad es 0
 * por encima del umbral de vida crítica y sube linealmente hasta el máximo;
 * el pulso es un seno [0, 1] periódico y rechaza períodos no positivos.
 */
class VignetteTest {

    private static final float EPS = 1e-6f;

    @Test
    void porEncimaDelUmbralNoHayVineta() {
        assertEquals(0f, Vignette.alphaAt(1f), EPS);
        assertEquals(0f, Vignette.alphaAt(Vignette.HP_THRESHOLD), EPS,
                "justo en el umbral: todavía no hay viñeta");
        assertEquals(0f, Vignette.alphaAt(0.9f), EPS);
    }

    @Test
    void conVidaACeroLaVinetaValeElMaximo() {
        assertEquals(Vignette.MAX_ALPHA, Vignette.alphaAt(0f), EPS);
    }

    @Test
    void entreUmbralYCeroLaRampaEsLineal() {
        float mitad = Vignette.HP_THRESHOLD / 2f;
        assertEquals(Vignette.MAX_ALPHA / 2f, Vignette.alphaAt(mitad), EPS,
                "a media vida crítica: media opacidad");
        // Monotonía: más vida, menos opacidad (rampa de 5 puntos, de 0 a MAX).
        float anterior = Vignette.MAX_ALPHA;
        for (float hp = 0f; hp <= Vignette.HP_THRESHOLD; hp += Vignette.HP_THRESHOLD / 4f) {
            float alpha = Vignette.alphaAt(hp);
            assertTrue(alpha <= anterior + EPS,
                    "con más vida no puede haber más opacidad (hp=" + hp + ")");
            anterior = alpha;
        }
        assertEquals(0f, anterior, EPS, "en el umbral la rampa llega a 0");
    }

    @Test
    void vidaNegativaNoPasaDelMaximo() {
        assertTrue(Vignette.alphaAt(-2f) <= Vignette.MAX_ALPHA + EPS,
                "HP negativo (muerto): la opacidad se aplasta al máximo");
    }

    @Test
    void elPulsoEsUnSenoPeriodicoEnZeroUno() {
        float periodo = Vignette.PULSE_PERIOD_SECONDS;
        assertEquals(0.5f, Vignette.pulseAlpha(0f, periodo), EPS, "seno en 0: medio pulso");
        assertEquals(1f, Vignette.pulseAlpha(periodo / 4f, periodo), EPS, "pico en el cuarto");
        assertEquals(0f, Vignette.pulseAlpha(3 * periodo / 4f, periodo), EPS,
                "valle en tres cuartos");
        assertEquals(Vignette.pulseAlpha(0f, periodo),
                Vignette.pulseAlpha(periodo, periodo), EPS, "período exacto");
        // Tolerancia más laxa: 7×0.85 no es exacto en float y el seno se
        // desvía unos 3e-6 del período nominal.
        assertEquals(0.5f, Vignette.pulseAlpha(7f * periodo, periodo), 2e-5f,
                "múltiplos enteros del período");
        for (float t = 0f; t < 5f; t += 0.13f) {
            float a = Vignette.pulseAlpha(t, periodo);
            assertTrue(a >= 0f && a <= 1f, "el pulso vive en [0, 1]: " + a);
        }
    }

    @Test
    void elPeriodoNoPositivoEsSerieInvalida() {
        assertThrows(IllegalArgumentException.class,
                () -> Vignette.pulseAlpha(1f, 0f));
        assertThrows(IllegalArgumentException.class,
                () -> Vignette.pulseAlpha(1f, -0.5f));
    }

    @Test
    void elBordeDeCuentaFinalLateMasRapidoQueElLatido() {
        assertTrue(Vignette.BORDER_PULSE_PERIOD_SECONDS < Vignette.PULSE_PERIOD_SECONDS,
                "el borde de la cuenta final debe latear más urgente que la viñeta");
    }
}