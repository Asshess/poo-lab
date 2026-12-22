package ve.ucab.crystalheist.client;

import java.util.Random;

/**
 * Síntesis de los SFX de F1 (decisión 7 de {@code docs/PROMPT-F1.md}):
 * PCM 16-bit mono a la tasa de muestreo pedida, con el mismo método del
 * beep del spike F0 (seno/barra barrida con fundido).
 *
 * <p>Cada método es puro y determinista: la misma tasa produce siempre la
 * misma señal, sin reloj ni estado. El ruido usa un {@link Random} con
 * semilla fija (regla de oro 4: nada de {@code Math.random()}).</p>
 */
public final class SfxSynth {

    /** Ataque (ms) que sube la envolvente hasta 1. */
    private static final float ATTACK_MS = 2f;
    /** Fundido final (ms) que lleva la envolvente a 0. */
    private static final float RELEASE_MS = 15f;

    private SfxSynth() {
    }

    /**
     * Disparo primario: barrido descendente de 880 a 220 Hz (barra) en
     * 90 ms.
     */
    public static short[] shoot(int sampleRate) {
        return sweepBarra(sampleRate, 0.09f, 880f, 220f, 0.5f);
    }

    /**
     * Golpe: barrido descendente grave de 160 a 60 Hz (barra) mezclado con
     * ruido, 120 ms, decaimiento rápido.
     */
    public static short[] hit(int sampleRate) {
        int n = (int) (sampleRate * 0.12f);
        Random noise = new Random(42);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            float t = (float) i / sampleRate;
            float freq = 160f + (60f - 160f) * (t / 0.12f);
            float carrier = barra(freq * t);
            float rnd = noise.nextFloat() * 2f - 1f;
            float env = (1f - t / 0.12f);
            out[i] = toSample((carrier * 0.6f + rnd * 0.4f) * env * 0.6f);
        }
        return fade(out, sampleRate);
    }

    /**
     * Bloque roto: tres golpes cortos (ruido con decaimiento) separados 70 ms,
     * 250 ms en total.
     */
    public static short[] blockBreak(int sampleRate) {
        int n = (int) (sampleRate * 0.25f);
        Random noise = new Random(7);
        short[] out = new short[n];
        float[] thumpStart = {0f, 0.07f, 0.14f};
        float[] thumpFreq = {90f, 70f, 55f};
        for (int i = 0; i < n; i++) {
            float t = (float) i / sampleRate;
            float sample = 0f;
            for (int k = 0; k < thumpStart.length; k++) {
                float local = t - thumpStart[k];
                if (local < 0f) {
                    continue;
                }
                float decay = 0.09f;
                float amp = local < decay ? 1f - local / decay : 0f;
                float freq = thumpFreq[k] + 40f * (1f - local / decay);
                sample += amp * (barra(freq * local) * 0.5f
                        + (noise.nextFloat() * 2f - 1f) * 0.5f);
            }
            out[i] = toSample(sample * 0.6f);
        }
        return fade(out, sampleRate);
    }

    /**
     * Habilidad: barrido ascendente de 220 a 880 Hz (seno) en 220 ms, con
     * una octava más suave para dar cuerpo.
     */
    public static short[] ability(int sampleRate) {
        int n = (int) (sampleRate * 0.22f);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            float t = (float) i / sampleRate;
            float frac = t / 0.22f;
            float freq = 220f + (880f - 220f) * frac;
            float carrier = seno(freq * t) + 0.3f * seno(freq * 2f * t);
            float env = 0.5f * (1f - frac * 0.3f);
            out[i] = toSample(carrier * env);
        }
        return fade(out, sampleRate);
    }

    /** Barra (cuadrada) de fase acumulada en radianes. */
    private static float barra(float phase) {
        return Math.sin(phase) >= 0f ? 1f : -1f;
    }

    /** Seno de fase acumulada en radianes. */
    private static float seno(float phase) {
        return (float) Math.sin(phase);
    }

    /**
     * Barrido de frecuencia lineal (barra) con fase integrada por muestras,
     * envolvente constante y fundido de salida.
     */
    private static short[] sweepBarra(int sampleRate, float seconds,
            float fromHz, float toHz, float amplitude) {
        int n = (int) (sampleRate * seconds);
        short[] out = new short[n];
        float phase = 0f;
        for (int i = 0; i < n; i++) {
            float t = (float) i / sampleRate;
            float freq = fromHz + (toHz - fromHz) * (t / seconds);
            phase += 2f * (float) Math.PI * freq / sampleRate;
            out[i] = toSample(barra(phase) * amplitude);
        }
        return fade(out, sampleRate);
    }

    /** Envolvente de ataque y fundido final (lineales). */
    private static short[] fade(short[] signal, int sampleRate) {
        int attack = (int) (sampleRate * ATTACK_MS / 1000f);
        int release = (int) (sampleRate * RELEASE_MS / 1000f);
        for (int i = 0; i < signal.length; i++) {
            float gain;
            if (i < attack) {
                gain = (float) i / Math.max(1, attack);
            } else if (i >= signal.length - release) {
                gain = (float) (signal.length - 1 - i) / Math.max(1, release);
            } else {
                gain = 1f;
            }
            signal[i] = toSample(signal[i] / 32767f * gain * 32767f);
        }
        return signal;
    }

    /** Convierte una amplitud en (−1, 1) a muestra 16-bit sin recorte. */
    private static short toSample(float amplitude) {
        float clamped = Math.max(-0.999f, Math.min(0.999f, amplitude));
        return (short) Math.round(clamped * 32767f);
    }
}
