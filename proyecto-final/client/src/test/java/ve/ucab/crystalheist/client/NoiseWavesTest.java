package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Ciclo de vida de las olas de ruido del cliente (F4 M1, doc 16 §M1):
 * spawn, expiración a {@link NoiseWaves#WAVE_LIFETIME_SECONDS}, progreso
 * 0→1, orden de llegada y {@link NoiseWaves#clear()} de revancha. Clase pura
 * (sin libGDX): el reloj entra por parámetro.
 */
class NoiseWavesTest {

    private NoiseWaves waves;

    @BeforeEach
    void preparar() {
        waves = new NoiseWaves();
    }

    @Test
    void unaOlaNaceVivaConProgresoCero() {
        waves.spawn(5.5f, 3.5f, 6f, 100f);
        assertFalse(waves.isEmpty(), "recién nacida no está vacía");
        List<NoiseWaves.Wave> activas = waves.active(100f);
        assertEquals(1, activas.size());
        NoiseWaves.Wave w = activas.get(0);
        assertEquals(5.5f, w.x());
        assertEquals(3.5f, w.y());
        assertEquals(6f, w.radius());
        assertEquals(0f, w.progress(), 1e-6f, "al nacer el progreso es 0");
    }

    @Test
    void laOlaExpiraALosSegundosDeVida() {
        waves.spawn(5.5f, 3.5f, 6f, 100f);
        waves.update(100f + NoiseWaves.WAVE_LIFETIME_SECONDS - 0.01f);
        assertEquals(1, waves.active(100f + NoiseWaves.WAVE_LIFETIME_SECONDS - 0.01f)
                .size(), "un frame antes de expirar sigue viva");
        // Margen de un milisegundo: 1.1f no es exacto en binario y la suma
        // puede redondear un peldaño por debajo del umbral.
        waves.update(100f + NoiseWaves.WAVE_LIFETIME_SECONDS + 0.001f);
        assertTrue(waves.isEmpty(), "al vencer la vida la ola se retira");
        assertTrue(waves.active(100f + NoiseWaves.WAVE_LIFETIME_SECONDS + 1f).isEmpty());
    }

    @Test
    void elProgresoCreceYQuedaTopeadoEnUno() {
        waves.spawn(1f, 2f, 3f, 0f);
        assertEquals(0.5f, waves.active(NoiseWaves.WAVE_LIFETIME_SECONDS / 2f)
                .get(0).progress(), 1e-6f);
        // Sin update: active() sigue funcionando con reloj pasado.
        assertEquals(1f, waves.active(NoiseWaves.WAVE_LIFETIME_SECONDS * 3f)
                .get(0).progress(), 1e-6f, "el progreso se tope en 1 (no crece más)");
    }

    @Test
    void elOrdenDeLlegadaSeConserva() {
        waves.spawn(1f, 1f, 6f, 0f);
        waves.spawn(2f, 2f, 9f, 0.1f);
        waves.spawn(3f, 3f, 10f, 0.2f);
        List<NoiseWaves.Wave> activas = waves.active(0.2f);
        assertEquals(3, activas.size());
        assertEquals(1f, activas.get(0).x());
        assertEquals(2f, activas.get(1).x());
        assertEquals(3f, activas.get(2).x());
    }

    @Test
    void clearBorraTodoParaLaRevancha() {
        waves.spawn(1f, 1f, 6f, 0f);
        waves.spawn(2f, 2f, 9f, 0.1f);
        waves.clear();
        assertTrue(waves.isEmpty(),
                "una revancha nueva no hereda las olas de la partida anterior");
    }
}