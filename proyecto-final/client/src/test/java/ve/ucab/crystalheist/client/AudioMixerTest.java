package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests del mezclador de audio (F4): defaults, aplastado a [0,1],
 * volúmenes efectivos, silencio, persistencia (round-trip de propiedades y
 * archivo) y tolerancia a archivo ausente o corrupto — la configuración de
 * audio nunca rompe el arranque.
 */
class AudioMixerTest {

    private static final float EPS = 1e-6f;

    @Test
    void losDefaultsSonLosDocumentados() {
        AudioMixer m = new AudioMixer();
        assertEquals(AudioMixer.DEFAULT_MASTER, m.master(), EPS);
        assertEquals(AudioMixer.DEFAULT_MUSIC, m.music(), EPS);
        assertEquals(AudioMixer.DEFAULT_SFX, m.sfx(), EPS);
        assertFalse(m.isMuted(), "el audio no arranca en silencio");
    }

    @Test
    void losVolumenesSeAplastanAlRango01() {
        AudioMixer m = new AudioMixer();
        m.setMaster(-0.5f);
        assertEquals(0f, m.master(), EPS, "negativo → 0");
        m.setMaster(1.5f);
        assertEquals(1f, m.master(), EPS, "mayor que 1 → 1");
        m.setMusic(-2f);
        assertEquals(0f, m.music(), EPS);
        m.setSfx(7f);
        assertEquals(1f, m.sfx(), EPS);
        m.setMusic(0.3f);
        assertEquals(0.3f, m.music(), EPS, "dentro del rango no se toca");
    }

    @Test
    void losVolumenesEfectivosSonMasterPorCanal() {
        AudioMixer m = new AudioMixer();
        assertEquals(AudioMixer.DEFAULT_MASTER * AudioMixer.DEFAULT_MUSIC,
                m.effectiveMusic(), EPS);
        assertEquals(AudioMixer.DEFAULT_MASTER * AudioMixer.DEFAULT_SFX,
                m.effectiveSfx(), EPS);
    }

    @Test
    void elSilencioPoneTodoAZeroYSePuedeConmutar() {
        AudioMixer m = new AudioMixer();
        m.toggleMute();
        assertTrue(m.isMuted());
        assertEquals(0f, m.effectiveMusic(), EPS, "mute → música a 0");
        assertEquals(0f, m.effectiveSfx(), EPS, "mute → SFX a 0");
        m.toggleMute();
        assertFalse(m.isMuted());
        assertTrue(m.effectiveSfx() > 0f, "al quitar el mute el sonido vuelve");
    }

    @Test
    void lasPropiedadesHacenRoundTrip() {
        AudioMixer m = new AudioMixer();
        m.setMaster(0.4f);
        m.setMusic(0.7f);
        m.setSfx(0.25f);
        m.setMuted(true);
        AudioMixer copia = AudioMixer.fromProperties(m.toProperties());
        assertEquals(0.4f, copia.master(), EPS);
        assertEquals(0.7f, copia.music(), EPS);
        assertEquals(0.25f, copia.sfx(), EPS);
        assertTrue(copia.isMuted());
    }

    @Test
    void propiedadesVaciasOInvalidasCaeADefaults() {
        AudioMixer vacio = AudioMixer.fromProperties(new Properties());
        assertEquals(AudioMixer.DEFAULT_MASTER, vacio.master(), EPS);
        assertEquals(AudioMixer.DEFAULT_MUSIC, vacio.music(), EPS);
        assertEquals(AudioMixer.DEFAULT_SFX, vacio.sfx(), EPS);
        assertFalse(vacio.isMuted());

        Properties corrupto = new Properties();
        corrupto.setProperty("master", "mucho");
        corrupto.setProperty("music", "");
        corrupto.setProperty("sfx", "NaN");
        AudioMixer m = AudioMixer.fromProperties(corrupto);
        assertEquals(AudioMixer.DEFAULT_MASTER, m.master(), EPS,
                "valor no numérico → default");
        assertEquals(AudioMixer.DEFAULT_MUSIC, m.music(), EPS);
        assertEquals(AudioMixer.DEFAULT_SFX, m.sfx(), EPS);

        Properties fuera = new Properties();
        fuera.setProperty("master", "12");
        assertEquals(1f, AudioMixer.fromProperties(fuera).master(), EPS,
                "fuera de rango → aplastado a 1");
    }

    @Test
    void cargarArchivoAusenteDaDefaults(@TempDir Path tmp) {
        AudioMixer m = AudioMixer.load(tmp.resolve("no-existe.properties"));
        assertEquals(AudioMixer.DEFAULT_MASTER, m.master(), EPS);
        assertEquals(AudioMixer.DEFAULT_MUSIC, m.music(), EPS);
        assertEquals(AudioMixer.DEFAULT_SFX, m.sfx(), EPS);
    }

    @Test
    void cargarArchivoCorruptoDaDefaults(@TempDir Path tmp) throws IOException {
        Path file = tmp.resolve(AudioMixer.FILE_NAME);
        // Bytes que no son un archivo de propiedades útil: las claves no
        // existen o los valores no parsean → defaults, sin lanzar.
        Files.write(file, new byte[] {(byte) 0xFF, (byte) 0xFE, 0x00, 0x7F,
                'x', '\n'});
        AudioMixer m = AudioMixer.load(file);
        assertEquals(AudioMixer.DEFAULT_MASTER, m.master(), EPS);
        assertEquals(AudioMixer.DEFAULT_MUSIC, m.music(), EPS);
        assertEquals(AudioMixer.DEFAULT_SFX, m.sfx(), EPS);
    }

    @Test
    void guardarYCargarConservaLaMezcla(@TempDir Path tmp) throws IOException {
        AudioMixer m = new AudioMixer();
        m.setMaster(0.33f);
        m.setMusic(0.66f);
        m.setSfx(0.99f);
        m.setMuted(true);
        Path file = tmp.resolve("sub/dir").resolve(AudioMixer.FILE_NAME);
        m.save(file);
        assertTrue(Files.isRegularFile(file), "save crea los directorios que faltan");
        AudioMixer copia = AudioMixer.load(file);
        assertEquals(0.33f, copia.master(), EPS);
        assertEquals(0.66f, copia.music(), EPS);
        assertEquals(0.99f, copia.sfx(), EPS);
        assertTrue(copia.isMuted());
    }

    @Test
    void elNombreDelArchivoEsEstable() {
        // La convención la sigue MainView (directorio de trabajo, junto a
        // client.properties): cambiarlo rompería la persistencia del usuario.
        assertEquals("audio.properties", AudioMixer.FILE_NAME);
    }
}