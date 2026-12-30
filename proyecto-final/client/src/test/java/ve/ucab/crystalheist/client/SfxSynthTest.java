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

    // ------------------------------------------------------------------
    // Catálogo F4 (doc 06 §6.2): duración exacta, no silencioso y fundido
    // final a cero. Las duraciones espejan las fórmulas de la síntesis
    // (tono/sweepBarra/secuencia/concat), incluida la de trap_place, que
    // concatena tres tramos con redondeo propio.
    // ------------------------------------------------------------------

    @Test
    void catalogoF4TieneDuracionSonidoYFundido() {
        record Caso(String nombre, java.util.function.IntUnaryOperator muestras,
                java.util.function.IntFunction<short[]> fab) {
        }
        Caso[] casos = {
                // interfaz
                new Caso("ui_hover", r -> (int) (r * 0.03f), SfxSynth::uiHover),
                new Caso("ui_click", r -> (int) (r * 0.03f) * 2, SfxSynth::uiClick),
                new Caso("ready", r -> (int) (r * 0.09f * 2), SfxSynth::ready),
                new Caso("count_tick", r -> (int) (r * 0.05f), SfxSynth::countTick),
                new Caso("match_start", r -> (int) (r * 0.11f * 4), SfxSynth::matchStart),
                new Caso("victory", r -> (int) (r * 0.15f * 4), SfxSynth::victory),
                new Caso("defeat", r -> (int) (r * 0.15f * 4), SfxSynth::defeat),
                // héroes
                new Caso("death", r -> (int) (r * 0.3f), SfxSynth::death),
                new Caso("respawn", r -> (int) (r * 0.25f), SfxSynth::respawn),
                new Caso("shield_on", r -> (int) (r * 0.12f * 2), SfxSynth::shieldOn),
                new Caso("pierce_shot", r -> (int) (r * 0.08f), SfxSynth::pierceShot),
                new Caso("trap_place",
                        r -> (int) (r * 0.06f) + (int) (r * 0.015f) + (int) (r * 0.045f),
                        SfxSynth::trapPlace),
                new Caso("trap_explode", r -> (int) (r * 0.4f), SfxSynth::trapExplode),
                // cristales
                new Caso("crystal_spawn", r -> (int) (r * 0.2f), SfxSynth::crystalSpawn),
                new Caso("crystal_pickup", r -> (int) (r * 0.12f), SfxSynth::crystalPickup),
                new Caso("crystal_drop", r -> (int) (r * 0.2f), SfxSynth::crystalDrop),
                new Caso("deposit",
                        r -> (int) (r * 0.06f) + (int) (r * 0.09f * 2), SfxSynth::deposit),
                // bonus
                new Caso("bonus", r -> (int) (r * 0.066f * 3), SfxSynth::bonus),
                // guardias y mapa
                new Caso("guard_alert",
                        r -> (int) (r * 0.04f) * 2 + (int) (r * 0.03f), SfxSynth::guardAlert),
                new Caso("guard_lost", r -> (int) (r * 0.1f * 2), SfxSynth::guardLost),
                new Caso("final_alarm", r -> (int) (r * 0.5f) * 2, SfxSynth::finalAlarm),
        };
        for (Caso c : casos) {
            short[] sfx = c.fab().apply(RATE);
            assertEquals(c.muestras().applyAsInt(RATE), sfx.length,
                    c.nombre() + ": duración inesperada");
            assertTrue(peak(sfx) > 500, c.nombre() + " no puede ser silencioso");
            assertTrue(Math.abs(sfx[sfx.length - 1]) <= 64,
                    c.nombre() + ": el fundido final debe llegar a ≈ 0");
        }
    }

    @Test
    void losLoopsDeAmbienteCasEnLasFronteras() {
        // guard_chase, core_hum y heartbeat se reproducen en loop: inicial y
        // final deben casar (≈ 0 frente al pico) para que el corte no suene
        // como clic.
        short[] chase = SfxSynth.guardChase(RATE);
        assertEquals((int) (RATE * 1.5f), chase.length, "guardChase debe durar 1.5 s");
        assertTrue(peak(chase) > 200, "guardChase no puede ser silencioso");
        assertTrue(Math.abs(chase[0]) <= 512 && Math.abs(chase[chase.length - 1]) <= 512,
                "guardChase debe casar en las fronteras del loop (tremolo en 0)");

        short[] hum = SfxSynth.coreHum(RATE);
        assertEquals((int) (RATE * 3f), hum.length, "coreHum debe durar 3 s");
        assertTrue(peak(hum) > 200, "coreHum no puede ser silencioso");
        assertTrue(Math.abs(hum[0]) <= 512 && Math.abs(hum[hum.length - 1]) <= 512,
                "coreHum debe casar en las fronteras del loop");

        // heartbeat (A11, F4 fase 2): doble pulso de 65 Hz en 0.8 s; los
        // pulsos decaen antes del corte y el fundido cierra la frontera.
        short[] beat = SfxSynth.heartbeat(RATE);
        assertEquals((int) (RATE * 0.8f), beat.length, "heartbeat debe durar 0.8 s");
        assertTrue(peak(beat) > 500, "heartbeat no puede ser silencioso");
        assertTrue(Math.abs(beat[0]) <= 512 && Math.abs(beat[beat.length - 1]) <= 512,
                "heartbeat debe casar en las fronteras del loop");
    }

    @Test
    void todaLaCatalogoF4EsDeterministaYValida() {
        assertArrayEquals(SfxSynth.victory(RATE), SfxSynth.victory(RATE),
                "la misma tasa debe producir la misma señal");
        assertArrayEquals(SfxSynth.guardChase(RATE), SfxSynth.guardChase(RATE));
        assertArrayEquals(SfxSynth.coreHum(RATE), SfxSynth.coreHum(RATE));
        assertArrayEquals(SfxSynth.heartbeat(RATE), SfxSynth.heartbeat(RATE));
        for (short[] sfx : new short[][] {SfxSynth.death(RATE), SfxSynth.trapExplode(RATE),
                SfxSynth.finalAlarm(RATE), SfxSynth.bonus(RATE), SfxSynth.heartbeat(RATE)}) {
            for (short sample : sfx) {
                assertTrue(sample >= -32768 && sample <= 32767,
                        "muestra fuera de rango 16-bit: " + sample);
            }
        }
    }

    private static int peak(short[] signal) {
        int max = 0;
        for (short sample : signal) {
            max = Math.max(max, Math.abs(sample));
        }
        return max;
    }
}
