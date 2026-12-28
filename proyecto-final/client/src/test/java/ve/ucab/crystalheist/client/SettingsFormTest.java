package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests del menú de ajustes (F4 fase 4, A4): navegación, pasos de volumen con
 * sus rangos ([0,1] por mucho que se pulse), conmutación de silencio y
 * pantalla completa, y «ver controles»/«Listo» como acciones que no ajustan.
 * Caso que viola el rango (pulsar muchísimas veces hacia arriba/abajo y
 * comprobar que se queda en 1.0 / 0.0) y el que lo cumple.
 */
class SettingsFormTest {

    private static SettingsForm form() {
        return new SettingsForm(new AudioMixer());
    }

    @Test
    void elConstructorRechazaUnMezcladorNulo() {
        assertThrows(NullPointerException.class, () -> new SettingsForm(null));
    }

    @Test
    void laNavegacionRecorreLasOpcionesYDaLaVuelta() {
        SettingsForm f = form();
        assertEquals(SettingsForm.Field.VOLUME_MASTER, f.field());
        f.moveField(1);
        assertEquals(SettingsForm.Field.VOLUME_MUSIC, f.field());
        f.moveField(1);
        assertEquals(SettingsForm.Field.VOLUME_SFX, f.field());
        f.moveField(1);
        assertEquals(SettingsForm.Field.MUTE, f.field());
        f.moveField(1);
        assertEquals(SettingsForm.Field.FULLSCREEN, f.field());
        f.moveField(1);
        assertEquals(SettingsForm.Field.CONTROLS, f.field());
        f.moveField(1);
        assertEquals(SettingsForm.Field.DONE, f.field());
        f.moveField(1);
        assertEquals(SettingsForm.Field.VOLUME_MASTER, f.field(), "da la vuelta al inicio");
        f.moveField(-1);
        assertEquals(SettingsForm.Field.DONE, f.field(), "hacia atrás también da la vuelta");
    }

    @Test
    void losVolumenesSeMuevenEnPasosDelDiezPorCiento() {
        SettingsForm f = form();
        f.selectField(SettingsForm.Field.VOLUME_MASTER);
        float before = f.master();
        f.adjust(1);
        assertEquals(before + SettingsForm.VOLUME_STEP, f.master(), 1e-6,
                "un paso a la derecha sube 0.1");
        f.adjust(-1);
        assertEquals(before, f.master(), 1e-6, "un paso a la izquierda lo devuelve");
    }

    @Test
    void elVolumenSeQuedaEnRangoAunqueSePulseDemasiado() {
        // Caso que viola el rango si no se aplastara: 100 pasos hacia arriba.
        SettingsForm f = form();
        f.selectField(SettingsForm.Field.VOLUME_MASTER);
        for (int i = 0; i < 100; i++) {
            f.adjust(1);
        }
        assertEquals(1.0f, f.master(), 1e-6, "el master se tope en 1.0");
        for (int i = 0; i < 200; i++) {
            f.adjust(-1);
        }
        assertEquals(0.0f, f.master(), 1e-6, "el master baje hasta 0.0");
        // igual con música y SFX (cada uno independiente)
        f.selectField(SettingsForm.Field.VOLUME_MUSIC);
        f.adjust(1);
        f.selectField(SettingsForm.Field.VOLUME_SFX);
        f.adjust(1);
        assertTrue(f.music() > 0f && f.sfx() > 0f, "los demás canales siguen moviéndose");
    }

    @Test
    void elSilencioConmuta() {
        SettingsForm f = form();
        f.selectField(SettingsForm.Field.MUTE);
        assertFalse(f.muted(), "empieza sin silencio");
        f.adjust(1);
        assertTrue(f.muted(), "un paso lo silencia");
        f.adjust(-1);
        assertFalse(f.muted(), "otro paso lo devuelve (el signo da igual al conmutar)");
    }

    @Test
    void laPantallaCompletaConmutaYPuedeSincronizarse() {
        SettingsForm f = form();
        f.selectField(SettingsForm.Field.FULLSCREEN);
        assertFalse(f.fullscreen(), "empieza en ventana");
        f.adjust(1);
        assertTrue(f.fullscreen(), "un paso la pone a pantalla completa");
        f.adjust(1);
        assertFalse(f.fullscreen(), "otro paso la devuelve");
        // la vista sincroniza el estado real de Gdx al abrir
        f.setFullscreen(true);
        assertTrue(f.fullscreen());
    }

    @Test
    void verControlesYListoNoAjustanNada() {
        SettingsForm f = form();
        float master = f.master();
        f.selectField(SettingsForm.Field.CONTROLS);
        f.adjust(1);
        f.adjust(-1);
        assertEquals(master, f.master(), 1e-6, "CONTROLS es una acción, no ajusta volumen");
        f.selectField(SettingsForm.Field.DONE);
        f.adjust(1);
        assertEquals(master, f.master(), 1e-6, "DONE es una acción, no ajusta volumen");
        assertFalse(f.muted(), "ni conmuta el silencio");
        assertFalse(f.fullscreen(), "ni la pantalla completa");
    }

    @Test
    void elPorcentajeReflejaElVolumenDeCadaCanal() {
        SettingsForm f = form();
        assertEquals(80, f.volumePercent(SettingsForm.Field.VOLUME_MASTER),
                "master por defecto 0.8 → 80 %");
        f.selectField(SettingsForm.Field.VOLUME_MASTER);
        f.adjust(1);
        assertEquals(90, f.volumePercent(SettingsForm.Field.VOLUME_MASTER));
        assertThrows(IllegalArgumentException.class,
                () -> f.volumePercent(SettingsForm.Field.MUTE),
                "pedir el % de un campo que no es de volumen lanza");
    }

    @Test
    void lasEtiquetasSonLegiblesYCubrenTodasLasOpciones() {
        SettingsForm f = form();
        for (SettingsForm.Field field : SettingsForm.Field.values()) {
            f.selectField(field);
            String label = f.fieldLabel();
            assertFalse(label == null || label.isBlank(), "toda opción tiene etiqueta: " + field);
        }
        f.selectField(SettingsForm.Field.VOLUME_MASTER);
        assertEquals("Volumen general", f.fieldLabel());
    }
}