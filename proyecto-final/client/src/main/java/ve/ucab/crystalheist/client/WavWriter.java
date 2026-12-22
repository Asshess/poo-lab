package ve.ucab.crystalheist.client;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Escribe señales PCM 16-bit mono como WAV (RIFF) de 44 bytes de cabecera.
 * Es lo mismo que el método del beep del spike F0, pero como clase pura y
 * testeable: la cabecera y el orden de bytes se prueban sin tocar disco en
 * la mayoría de los casos (ver {@code WavWriterTest}).
 */
public final class WavWriter {

    /** Tamaño fijo de la cabecera RIFF/WAVE de PCM 16-bit mono. */
    public static final int HEADER_SIZE = 44;

    private WavWriter() {
    }

    /**
     * Construye la cabecera RIFF para un PCM 16-bit mono.
     *
     * @param sampleRate tasa de muestreo en Hz
     * @param sampleCount número de muestras
     * @return los 44 bytes de cabecera
     */
    public static byte[] header(int sampleRate, int sampleCount) {
        int dataBytes = sampleCount * 2;
        ByteBuffer buf = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN);
        buf.put("RIFF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        buf.putInt(36 + dataBytes);
        buf.put("WAVE".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        buf.put("fmt ".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        buf.putInt(16); // tamaño del chunk fmt
        buf.putShort((short) 1); // PCM
        buf.putShort((short) 1); // mono
        buf.putInt(sampleRate);
        buf.putInt(sampleRate * 2); // byte rate
        buf.putShort((short) 2); // block align
        buf.putShort((short) 16); // bits por muestra
        buf.put("data".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        buf.putInt(dataBytes);
        return buf.array();
    }

    /**
     * Escribe un archivo WAV con la señal dada.
     *
     * @param out        destino (se crea o se sobreescribe)
     * @param signal     muestras PCM 16-bit
     * @param sampleRate tasa de muestreo en Hz
     * @throws IOException si no se puede escribir
     */
    public static void write(Path out, short[] signal, int sampleRate) throws IOException {
        ByteBuffer buf = ByteBuffer.allocate(HEADER_SIZE + signal.length * 2)
                .order(ByteOrder.LITTLE_ENDIAN);
        buf.put(header(sampleRate, signal.length));
        for (short sample : signal) {
            buf.putShort(sample);
        }
        Files.write(out, buf.array());
    }

    /**
     * Escribe y lanza {@link UncheckedIOException} en vez de propagar la
     * checked (para el generador, donde una salida imposible justifica
     * detenerse).
     */
    public static void writeOrThrow(Path out, short[] signal, int sampleRate) {
        try {
            write(out, signal, sampleRate);
        } catch (IOException e) {
            throw new UncheckedIOException("no se pudo escribir " + out, e);
        }
    }
}
