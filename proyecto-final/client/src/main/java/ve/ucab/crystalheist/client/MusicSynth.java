package ve.ucab.crystalheist.client;

/**
 * Música sintetizada de F4 (doc {@code 06} §6.3, mínimo viable): loop de
 * menú, loop de partida y capa «más intensa» de la cuenta final. 100 %
 * procedural (seno/barra, sin ruido): los loops son <b>sin costura</b>
 * porque cada nota llega a amplitud 0 en sus fronteras (envolvente de
 * ataque/release) y el barrido de la cuenta final completa un número
 * entero de ciclos en su período (frecuencia media 660 Hz × 2 s = 1320
 * ciclos).
 *
 * <p>Misma técnica que {@link SfxSynth}: métodos puros y deterministas
 * (sin reloj ni estado). La mezcla con los SFX y el «ducking» de la
 * cuenta final los aplica {@link GameAudio} (la música de partida baja
 * al 40 % cuando empieza la cuenta, doc 06 §6.3).</p>
 */
public final class MusicSynth {

    /** Duración del loop de menú (s). */
    public static final float MENU_SECONDS = 12f;
    /** Duración del loop de partida (s). */
    public static final float MATCH_SECONDS = 8f;
    /** Duración de la capa de cuenta final (s). */
    public static final float FINAL_SECONDS = 2f;

    private MusicSynth() {
    }

    /**
     * Loop de menú (12 s): pad de La menor (A2+E3+A3) que «respira» con
     * ataques y fundidos largos, arpegio suave de 16 notas y un bajo cada
     * 3 s. Calmada y sigilosa.
     */
    public static short[] menuLoop(int sampleRate) {
        float[] buf = new float[(int) (sampleRate * MENU_SECONDS)];
        // pad sostenido (ataque/fundido de 0.5 s: la respiración del loop)
        nota(buf, sampleRate, 110f, 0f, MENU_SECONDS, 0.085f, false, 0.5f, 0.5f);
        nota(buf, sampleRate, 164.81f, 0f, MENU_SECONDS, 0.07f, false, 0.5f, 0.5f);
        nota(buf, sampleRate, 220f, 0f, MENU_SECONDS, 0.06f, false, 0.5f, 0.5f);
        // arpegio: 16 notas de 0.75 s (ola ascendente/descendente en La menor)
        float[] arp = {220f, 261.63f, 329.63f, 440f, 523.25f, 440f, 329.63f, 261.63f,
                220f, 261.63f, 329.63f, 440f, 329.63f, 523.25f, 440f, 329.63f};
        for (int k = 0; k < arp.length; k++) {
            nota(buf, sampleRate, arp[k], k * 0.75f, 0.7f, 0.13f, false, 0.01f, 0.25f);
        }
        // bajo: A1 cada 3 s (barra, corto)
        for (int k = 0; k < 4; k++) {
            nota(buf, sampleRate, 55f, k * 3f, 0.6f, 0.1f, true, 0.01f, 0.2f);
        }
        return render(buf);
    }

    /**
     * Loop de partida (8 s): bajo motivante en corcheas (La menor con paso
     * a Sol y Fa) + arpegio agudo. Tensión sin prisa; el barrido de la
     * cuenta final ({@link #finalLoop}) se mezcla encima rebajando este.
     */
    public static short[] matchLoop(int sampleRate) {
        float[] buf = new float[(int) (sampleRate * MATCH_SECONDS)];
        // bajo: 32 pasos de 0.25 s (cuatro compases de 2 s: Am Am G F)
        float[] bajo = {
                55f, 55f, 110f, 55f, 55f, 55f, 110f, 55f,
                55f, 55f, 110f, 55f, 55f, 55f, 110f, 55f,
                49f, 49f, 98f, 49f, 49f, 49f, 98f, 49f,
                43.65f, 43.65f, 87.31f, 43.65f, 43.65f, 43.65f, 87.31f, 43.65f};
        for (int k = 0; k < bajo.length; k++) {
            nota(buf, sampleRate, bajo[k], k * 0.25f, 0.2f, 0.15f, true, 0.005f, 0.06f);
        }
        // arpegio: 32 notas de 0.25 s (A4-E5-C5-A5)
        float[] arp = {440f, 659.25f, 523.25f, 880f};
        for (int k = 0; k < 32; k++) {
            nota(buf, sampleRate, arp[k % 4], k * 0.25f, 0.2f, 0.085f, false, 0.005f, 0.08f);
        }
        return render(buf);
    }

    /**
     * Capa de cuenta final (2 s, más intensa): pulso de 8 Hz sobre 880 Hz,
     * barrido ascendente 440→880 Hz (fase continua en el loop: 1320 ciclos
     * exactos) y bombo grave. {@link GameAudio} la reproduce en loop con
     * la música de partida rebajada al 40 % (doc 06 §6.3).
     */
    public static short[] finalLoop(int sampleRate) {
        float[] buf = new float[(int) (sampleRate * FINAL_SECONDS)];
        // pulso: 16 golpes de 0.125 s (8 Hz)
        for (int k = 0; k < 16; k++) {
            nota(buf, sampleRate, 880f, k * 0.125f, 0.08f, 0.1f, true, 0.003f, 0.03f);
        }
        // barrido ascendente continuo 440→880 Hz en todo el período
        chirp(buf, sampleRate, 440f, 880f, 0.09f);
        // bombo: 110 Hz cada 0.5 s
        for (int k = 0; k < 4; k++) {
            nota(buf, sampleRate, 110f, k * 0.5f, 0.35f, 0.13f, true, 0.005f, 0.12f);
        }
        return render(buf);
    }

    // ------------------------------------------------------------------
    // Síntesis (helpers puros)
    // ------------------------------------------------------------------

    /**
     * Suma una nota (seno o barra) de {@code dur} segundos empezando en
     * {@code start}, con envolvente trapezoidal: 0→1 en {@code attack} s
     * y 1→0 en {@code release} s. Las fronteras quedan a amplitud 0, así
     * el loop no tiene costura ni importa la fase de la nota.
     */
    private static void nota(float[] buf, int sampleRate, float hz, float start,
            float dur, float amplitude, boolean square, float attack, float release) {
        int from = (int) (start * sampleRate);
        int to = Math.min(buf.length, (int) ((start + dur) * sampleRate));
        float fase = 0f;
        for (int i = from; i < to; i++) {
            float t = (float) (i - from) / sampleRate;
            float env = envolvente(t, dur, attack, release);
            fase += 2f * (float) Math.PI * hz / sampleRate;
            float onda = square ? barra(fase) : seno(fase);
            buf[i] += onda * amplitude * env;
        }
    }

    /**
     * Barrido senoidal de {@code fromHz} a {@code toHz} que ocupa TODO el
     * buffer (la capa de cuenta final). La fase es analítica
     * {@code φ(t) = 2π·(f0·t + (f1−f0)·t²/(2·T))}; en {@code t=T} vale
     * {@code 2π·T·(f0+f1)/2}, entero para 440→880 Hz en 2 s (1320
     * ciclos), así que el loop de la fase es continuo. Un rampa mínima
     * (3 ms) en las fronteras evita clics por redondeo.
     */
    private static void chirp(float[] buf, int sampleRate, float fromHz, float toHz,
            float amplitude) {
        float t0 = FINAL_SECONDS;
        float delta = toHz - fromHz;
        for (int i = 0; i < buf.length; i++) {
            float t = (float) i / sampleRate;
            float fase = 2f * (float) Math.PI * (fromHz * t + delta * t * t / (2f * t0));
            float env = Math.min(1f, Math.min(t / 0.003f, (t0 - t) / 0.003f));
            buf[i] += seno(fase) * amplitude * Math.max(0f, env);
        }
    }

    /** Envolvente trapezoidal en [0,1]: sube en {@code attack}, baja en {@code release}. */
    private static float envolvente(float t, float dur, float attack, float release) {
        float up = attack <= 0f ? 1f : Math.min(1f, t / attack);
        float down = release <= 0f ? 1f : Math.min(1f, (dur - t) / release);
        return Math.max(0f, Math.min(up, down));
    }

    /** Convierte la mezcla float a PCM 16-bit con margen de recorte (±0.95). */
    private static short[] render(float[] buf) {
        short[] out = new short[buf.length];
        for (int i = 0; i < buf.length; i++) {
            float v = Math.max(-0.95f, Math.min(0.95f, buf[i]));
            out[i] = (short) Math.round(v * 32767f);
        }
        return out;
    }

    private static float seno(float phase) {
        return (float) Math.sin(phase);
    }

    private static float barra(float phase) {
        return Math.sin(phase) >= 0f ? 1f : -1f;
    }
}