package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests de la música sintetizada (F4): duración exacta de cada pista, no
 * silenciosa, sin recorte más allá del margen de {@code render} (±0.95),
 * determinismo y fronteras a amplitud ≈ 0 (los loops se reproducen en
 * bucle: inicial y final deben casar sin clic).
 */
class MusicSynthTest {

    private static final int RATE = 44100;
    /** Techo de {@code render}: ±0.95 × 32767 redondeado. */
    private static final int CLAMP = (int) Math.round(0.95f * 32767f);

    @Test
    void menuLoopTieneLaDuracionEsperada() {
        short[] music = MusicSynth.menuLoop(RATE);
        assertEquals((int) (RATE * MusicSynth.MENU_SECONDS), music.length,
                "menuLoop debe durar 12 s");
    }

    @Test
    void matchLoopTieneLaDuracionEsperada() {
        short[] music = MusicSynth.matchLoop(RATE);
        assertEquals((int) (RATE * MusicSynth.MATCH_SECONDS), music.length,
                "matchLoop debe durar 8 s");
    }

    @Test
    void finalLoopTieneLaDuracionEsperada() {
        short[] music = MusicSynth.finalLoop(RATE);
        assertEquals((int) (RATE * MusicSynth.FINAL_SECONDS), music.length,
                "finalLoop debe durar 2 s");
    }

    @Test
    void lasTresPistasSuenanSinRecortar() {
        for (short[] music : new short[][] {MusicSynth.menuLoop(RATE),
                MusicSynth.matchLoop(RATE), MusicSynth.finalLoop(RATE)}) {
            int pico = peak(music);
            assertTrue(pico > 3000, "la música no puede ser silenciosa");
            assertTrue(pico <= CLAMP,
                    "la música no puede recortar más que el margen de render (±0.95)");
        }
    }

    @Test
    void lasPistasSonDeterministas() {
        assertArrayEquals(MusicSynth.menuLoop(RATE), MusicSynth.menuLoop(RATE),
                "menuLoop debe producir la misma señal");
        assertArrayEquals(MusicSynth.matchLoop(RATE), MusicSynth.matchLoop(RATE));
        assertArrayEquals(MusicSynth.finalLoop(RATE), MusicSynth.finalLoop(RATE));
    }

    @Test
    void losLoopsCasEnLasFronteras() {
        // Las tres pistas suenan en loop: la primera y la última muestra
        // deben valer ≈ 0 (envolventes/trémolos en cero) para que el corte
        // no suene como clic.
        for (short[] music : new short[][] {MusicSynth.menuLoop(RATE),
                MusicSynth.matchLoop(RATE), MusicSynth.finalLoop(RATE)}) {
            assertTrue(Math.abs(music[0]) <= 100,
                    "la primera muestra debe estar en cero (loop sin costura)");
            assertTrue(Math.abs(music[music.length - 1]) <= 100,
                    "la última muestra debe estar en cero (loop sin costura)");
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