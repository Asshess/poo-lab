package ve.ucab.crystalheist.client.dev;

import java.nio.file.Path;
import java.nio.file.Paths;
import ve.ucab.crystalheist.client.SfxSynth;
import ve.ucab.crystalheist.client.WavWriter;

/**
 * Herramienta de desarrollo: genera los SFX de F1 (disparo, golpe, bloque
 * roto y habilidad) como WAV 16-bit mono 44100 en
 * {@code client/src/main/resources/sfx/} a partir de {@link SfxSynth}.
 *
 * <p>Uso: compilar y correr una vez (o después de cambiar la síntesis):
 * <pre>java -cp client/target/classes ve.ucab.crystalheist.client.dev.SfxGenerator client/src/main/resources/sfx</pre>
 * Cada WAV generado lleva su fila en {@code CREDITS.md}.</p>
 */
public final class SfxGenerator {

    /** Tasa de muestreo de los SFX (idéntica al beep del spike F0). */
    public static final int SAMPLE_RATE = 44100;

    private SfxGenerator() {
    }

    public static void main(String[] args) {
        Path dir = args.length > 0 ? Paths.get(args[0]) : Paths.get("client/src/main/resources/sfx");
        WavWriter.writeOrThrow(dir.resolve("shoot.wav"), SfxSynth.shoot(SAMPLE_RATE), SAMPLE_RATE);
        WavWriter.writeOrThrow(dir.resolve("hit.wav"), SfxSynth.hit(SAMPLE_RATE), SAMPLE_RATE);
        WavWriter.writeOrThrow(dir.resolve("block_break.wav"), SfxSynth.blockBreak(SAMPLE_RATE), SAMPLE_RATE);
        WavWriter.writeOrThrow(dir.resolve("ability.wav"), SfxSynth.ability(SAMPLE_RATE), SAMPLE_RATE);
        System.out.println("SFX generados en " + dir.toAbsolutePath());
    }
}
