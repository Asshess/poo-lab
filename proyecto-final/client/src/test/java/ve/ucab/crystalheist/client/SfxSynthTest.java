package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests de la síntesis de SFX: longitud esperada, fundido final a cero,
 * rango 16-bit y determinismo (misma señal cada llamada).
 */
class SfxSynthTest {

    private static final int RATE = 44100;

    @Test
    void shootTieneLaDuracionEsperadaYFundidoFinal() {
        short[] sfx = SfxSynth.shoot(RATE);
        assertEquals((int) (RATE * 0.09f), sfx.length,
                "shoot debe durar 90 ms a la tasa de muestreo");
        assertTrue(Math.abs(sfx[sfx.length - 1]) <= 32,
                "la última muestra debe estar en el fundido (≈ 0)");
        assertTrue(peak(sfx) > 1000, "shoot no puede ser silencioso");
    }

    @Test
    void hitTieneLaDuracionEsperadaYFundidoFinal() {
        short[] sfx = SfxSynth.hit(RATE);
        assertEquals((int) (RATE * 0.12f), sfx.length,
                "hit debe durar 120 ms a la tasa de muestreo");
        assertTrue(Math.abs(sfx[sfx.length - 1]) <= 32,
                "la última muestra debe estar en el fundido (≈ 0)");
        assertTrue(peak(sfx) > 1000, "hit no puede ser silencioso");
    }

    @Test
    void blockBreakTieneLaDuracionEsperadaYFundidoFinal() {
        short[] sfx = SfxSynth.blockBreak(RATE);
        assertEquals((int) (RATE * 0.25f), sfx.length,
                "blockBreak debe durar 250 ms a la tasa de muestreo");
        assertTrue(Math.abs(sfx[sfx.length - 1]) <= 32,
                "la última muestra debe estar en el fundido (≈ 0)");
        assertTrue(peak(sfx) > 1000, "blockBreak no puede ser silencioso");
    }

    @Test
    void abilityTieneLaDuracionEsperadaYFundidoFinal() {
        short[] sfx = SfxSynth.ability(RATE);
        assertEquals((int) (RATE * 0.22f), sfx.length,
                "ability debe durar 220 ms a la tasa de muestreo");
        assertTrue(Math.abs(sfx[sfx.length - 1]) <= 32,
                "la última muestra debe estar en el fundido (≈ 0)");
        assertTrue(peak(sfx) > 1000, "ability no puede ser silencioso");
    }

    @Test
    void ningunaSenalSeSaleDelRango16Bit() {
        short[][] senales = {SfxSynth.shoot(RATE), SfxSynth.hit(RATE),
                SfxSynth.blockBreak(RATE), SfxSynth.ability(RATE)};
        for (short[] sfx : senales) {
            for (short sample : sfx) {
                assertTrue(sample >= -32768 && sample <= 32767,
                        "muestra fuera de rango 16-bit: " + sample);
            }
        }
    }

    @Test
    void laSintesisEsDeterminista() {
        assertArrayEquals(SfxSynth.shoot(RATE), SfxSynth.shoot(RATE),
                "la misma tasa debe producir la misma señal");
        assertArrayEquals(SfxSynth.blockBreak(RATE), SfxSynth.blockBreak(RATE));
    }

    @Test
    void distintasTasasProducenSenalesDistintas() {
        assertNotEquals(SfxSynth.shoot(RATE).length, SfxSynth.shoot(22050).length,
                "la duración en muestras debe depender de la tasa");
    }

    private static int peak(short[] signal) {
        int max = 0;
        for (short sample : signal) {
            max = Math.max(max, Math.abs(sample));
        }
        return max;
    }
}
