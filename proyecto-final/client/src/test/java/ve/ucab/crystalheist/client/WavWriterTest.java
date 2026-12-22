package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests del escritor WAV: la cabecera RIFF debe ser válida (máscaras,
 * tamaños y orden de bytes) y el PCM escrito debe leerse igual que el
 * original (ida y vuelta).
 */
class WavWriterTest {

    @TempDir
    Path tempDir;

    @Test
    void laCabeceraEsValidaParaPcm16BitMono() {
        byte[] header = WavWriter.header(44100, 1000);
        assertEquals(WavWriter.HEADER_SIZE, header.length,
                "la cabecera RIFF de PCM 16-bit mono tiene 44 bytes");
        ByteBuffer buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(0x46464952, buf.getInt(), "debe empezar con 'RIFF' (little-endian)");
        assertEquals(36 + 2000, buf.getInt(), "tamaño del chunk RIFF = 36 + datos");
        assertEquals(0x45564157, buf.getInt(), "debe seguir con 'WAVE'");
        assertEquals(0x20746D66, buf.getInt(), "chunk 'fmt ' (con espacio)");
        assertEquals(16, buf.getInt(), "el chunk fmt de PCM tiene 16 bytes");
        assertEquals(1, buf.getShort(), "formato PCM = 1");
        assertEquals(1, buf.getShort(), "mono = 1 canal");
        assertEquals(44100, buf.getInt(), "tasa de muestreo");
        assertEquals(88200, buf.getInt(), "byte rate = tasa * 2");
        assertEquals(2, buf.getShort(), "block align = 2 bytes");
        assertEquals(16, buf.getShort(), "16 bits por muestra");
        assertEquals(0x61746164, buf.getInt(), "chunk 'data'");
        assertEquals(2000, buf.getInt(), "tamaño de datos = muestras * 2");
    }

    @Test
    void elPcmEscritoSeLeeIgual() throws IOException {
        short[] pcm = new short[500];
        for (int i = 0; i < pcm.length; i++) {
            pcm[i] = (short) (i * 137 % 6000 - 3000);
        }
        Path out = tempDir.resolve("prueba.wav");
        WavWriter.write(out, pcm, 22050);

        byte[] bytes = Files.readAllBytes(out);
        assertEquals(WavWriter.HEADER_SIZE + pcm.length * 2, bytes.length,
                "el archivo debe ser cabecera + 2 bytes por muestra");
        byte[] data = java.util.Arrays.copyOfRange(bytes, WavWriter.HEADER_SIZE, bytes.length);
        ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        short[] read = new short[pcm.length];
        for (int i = 0; i < pcm.length; i++) {
            read[i] = buf.getShort();
        }
        assertArrayEquals(pcm, read, "el PCM escrito debe leerse idéntico");
    }

    @Test
    void unaSenalVaciaProduceSoloLaCabecera() throws IOException {
        Path out = tempDir.resolve("vacio.wav");
        WavWriter.write(out, new short[0], 44100);
        assertEquals(WavWriter.HEADER_SIZE, Files.size(out),
                "sin muestras solo hay cabecera");
    }
}
