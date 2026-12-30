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

    // ------------------------------------------------------------------
    // Catálogo F4 (doc 06 §6.2): interfaz, héroes, cristales, bonus,
    // guardias y mapa. Misma técnica que los de F1 (puros y deterministas;
    // el ruido usa {@link Random} con semilla fija).
    // ------------------------------------------------------------------

    /** Hover de menú: blip brevísimo de 1200 Hz (30 ms), muy suave. */
    public static short[] uiHover(int sampleRate) {
        return tono(sampleRate, 0.03f, 1200f, 1200f, 0.22f, false);
    }

    /** Click de menú: dos blips encadenados (800 → 1200 Hz, 60 ms). */
    public static short[] uiClick(int sampleRate) {
        short[] a = tono(sampleRate, 0.03f, 800f, 800f, 0.4f, false);
        short[] b = tono(sampleRate, 0.03f, 1200f, 1200f, 0.4f, false);
        return concat(a, b);
    }

    /** «Listo»: confirmación de dos notas (660 → 880 Hz, 180 ms). */
    public static short[] ready(int sampleRate) {
        return secuencia(sampleRate, 0.09f, new float[] {660f, 880f}, 0.45f, false);
    }

    /** Tic-tac de cuenta (lobby 3-2-1 y cuenta final): clic seco de 50 ms. */
    public static short[] countTick(int sampleRate) {
        int n = (int) (sampleRate * 0.05f);
        Random ruido = new Random(3);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            float t = (float) i / sampleRate;
            float env = 1f - t / 0.05f;
            float muestra = seno(2f * (float) Math.PI * 1000f * t) * 0.6f
                    + (ruido.nextFloat() * 2f - 1f) * 0.4f;
            out[i] = toSample(muestra * env * env * 0.55f);
        }
        return fade(out, sampleRate);
    }

    /** Inicio de partida: fanfarria ascendente de 4 notas (440 ms). */
    public static short[] matchStart(int sampleRate) {
        return secuencia(sampleRate, 0.11f, new float[] {440f, 554f, 659f, 880f}, 0.5f, true);
    }

    /** Victoria: sting ascendente de 4 notas (600 ms). */
    public static short[] victory(int sampleRate) {
        return secuencia(sampleRate, 0.15f, new float[] {523f, 659f, 784f, 1046f}, 0.55f, true);
    }

    /** Derrota: sting descendente de 4 notas (600 ms), más grave. */
    public static short[] defeat(int sampleRate) {
        return secuencia(sampleRate, 0.15f, new float[] {440f, 349f, 293f, 220f}, 0.5f, false);
    }

    /** Muerte: barrido grave descendente (300 → 80 Hz) con ruido, 300 ms. */
    public static short[] death(int sampleRate) {
        int n = (int) (sampleRate * 0.3f);
        Random ruido = new Random(21);
        short[] out = new short[n];
        float fase = 0f;
        for (int i = 0; i < n; i++) {
            float t = (float) i / sampleRate;
            float freq = 300f + (80f - 300f) * (t / 0.3f);
            fase += 2f * (float) Math.PI * freq / sampleRate;
            float env = 1f - t / 0.3f;
            float muestra = barra(fase) * 0.6f
                    + (ruido.nextFloat() * 2f - 1f) * 0.25f * env;
            out[i] = toSample(muestra * env * 0.6f);
        }
        return fade(out, sampleRate);
    }

    /** Respawn: brillo ascendente (400 → 1200 Hz) con octava, 250 ms. */
    public static short[] respawn(int sampleRate) {
        int n = (int) (sampleRate * 0.25f);
        short[] out = new short[n];
        float fase = 0f;
        for (int i = 0; i < n; i++) {
            float t = (float) i / sampleRate;
            float freq = 400f + (1200f - 400f) * (t / 0.25f);
            fase += 2f * (float) Math.PI * freq / sampleRate;
            float env = 0.5f + 0.5f * (t / 0.25f);
            out[i] = toSample((seno(fase) + 0.3f * seno(2f * fase)) * env * 0.45f);
        }
        return fade(out, sampleRate);
    }

    /** Escudo ON (Tanque): dos notas ascendentes (330 → 495 Hz, 240 ms). */
    public static short[] shieldOn(int sampleRate) {
        return secuencia(sampleRate, 0.12f, new float[] {330f, 495f}, 0.5f, false);
    }

    /** Disparo perforante (Tirador): barrido agudo 1320 → 440 Hz, 80 ms. */
    public static short[] pierceShot(int sampleRate) {
        return sweepBarra(sampleRate, 0.08f, 1320f, 440f, 0.45f);
    }

    /** Colocar trampa: golpe grave (180 Hz) con clic, 120 ms. */
    public static short[] trapPlace(int sampleRate) {
        short[] golpe = tono(sampleRate, 0.06f, 180f, 120f, 0.55f, true);
        short[] clic = tono(sampleRate, 0.015f, 1200f, 1200f, 0.4f, false);
        short[] silencio = new short[(int) (sampleRate * 0.045f)];
        return concat(concat(golpe, clic), silencio);
    }

    /** Explosión de trampa: ruido en decaimiento + barrido 150 → 40 Hz, 400 ms. */
    public static short[] trapExplode(int sampleRate) {
        int n = (int) (sampleRate * 0.4f);
        Random ruido = new Random(13);
        short[] out = new short[n];
        float fase = 0f;
        for (int i = 0; i < n; i++) {
            float t = (float) i / sampleRate;
            float freq = 150f + (40f - 150f) * (t / 0.4f);
            fase += 2f * (float) Math.PI * freq / sampleRate;
            float env = (1f - t / 0.4f);
            float muestra = (ruido.nextFloat() * 2f - 1f) * 0.6f + barra(fase) * 0.5f;
            out[i] = toSample(muestra * env * env * 0.75f);
        }
        return fade(out, sampleRate);
    }

    /** Cristal aparece: campana suave de 1568 Hz con octava, 200 ms. */
    public static short[] crystalSpawn(int sampleRate) {
        int n = (int) (sampleRate * 0.2f);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            float t = (float) i / sampleRate;
            float env = 1f - t / 0.2f;
            float muestra = seno(2f * (float) Math.PI * 1568f * t)
                    + 0.3f * seno(2f * (float) Math.PI * 3136f * t);
            out[i] = toSample(muestra * env * env * 0.3f);
        }
        return fade(out, sampleRate);
    }

    /** Recoger cristal: barrido ascendente 880 → 1320 Hz, 120 ms (S8: el
     *  pitch por cristal lo aplica quien reproduce, {@code SfxMap.pickupPitch}). */
    public static short[] crystalPickup(int sampleRate) {
        return tono(sampleRate, 0.12f, 880f, 1320f, 0.45f, false);
    }

    /** Cristal derramado al morir: barrido descendente 900 → 300 Hz, 200 ms. */
    public static short[] crystalDrop(int sampleRate) {
        return tono(sampleRate, 0.2f, 900f, 300f, 0.4f, false);
    }

    /** Depósito: golpe grave + campana ascendente (523 → 784 Hz), 240 ms. */
    public static short[] deposit(int sampleRate) {
        short[] golpe = tono(sampleRate, 0.06f, 150f, 100f, 0.5f, true);
        short[] campana = secuencia(sampleRate, 0.09f, new float[] {523f, 784f}, 0.45f, false);
        return concat(golpe, campana);
    }

    /** Bonus recogido: arpegio brillante ascendente (784 → 1175 Hz, 200 ms). */
    public static short[] bonus(int sampleRate) {
        return secuencia(sampleRate, 0.066f, new float[] {784f, 988f, 1175f}, 0.5f, false);
    }

    /** Alerta de guardia: dos pitidos agudos y secos (1500 Hz, 150 ms). */
    public static short[] guardAlert(int sampleRate) {
        short[] a = tono(sampleRate, 0.04f, 1500f, 1500f, 0.55f, true);
        short[] pausa = new short[(int) (sampleRate * 0.03f)];
        short[] b = tono(sampleRate, 0.04f, 1500f, 1500f, 0.55f, true);
        return concat(concat(a, pausa), b);
    }

    /**
     * Persecución de guardia (loop suave): pulso grave de 110 Hz a 4 Hz con
     * textura de ruido, 1.5 s. Periódico (ciclos enteros) para loop sin
     * costura: 110 Hz × 1.5 s = 165 ciclos y 4 Hz × 1.5 s = 6 pulsos.
     */
    public static short[] guardChase(int sampleRate) {
        float periodo = 1.5f;
        int n = (int) (sampleRate * periodo);
        Random ruido = new Random(31);
        short[] out = new short[n];
        float fase = 0f;
        for (int i = 0; i < n; i++) {
            float t = (float) i / sampleRate;
            fase += 2f * (float) Math.PI * 110f / sampleRate;
            // tremolo suave de 4 Hz: vale 0 en t=0 y t=período (el loop casa;
            // una puerta dura cortaría en la frontera y sonaría un clic)
            float puerta = 0.5f * (1f - (float) Math.cos(2f * (float) Math.PI * 4f * t));
            float muestra = barra(fase) * 0.5f * puerta
                    + (ruido.nextFloat() * 2f - 1f) * 0.12f * puerta;
            out[i] = toSample(muestra * 0.35f);
        }
        // sin fade(): el loop casa porque el carrier (165 ciclos enteros),
        // el tremolo (0 en ambas fronteras) y el ruido (× puerta = 0 en las
        // fronteras) son continuos en el corte.
        return out;
    }

    /** Guardia pierde el objetivo: dos notas suaves descendentes (200 ms). */
    public static short[] guardLost(int sampleRate) {
        return secuencia(sampleRate, 0.1f, new float[] {600f, 400f}, 0.3f, false);
    }

    /**
     * Zumbido ambiente del Núcleo (loop): 60 + 90 Hz con LFO de 1 Hz, 3 s.
     * Periódico (60×3=180, 90×3=270 y 1×3=3 ciclos enteros) para loop sin
     * costura.
     */
    public static short[] coreHum(int sampleRate) {
        float periodo = 3f;
        int n = (int) (sampleRate * periodo);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            float t = (float) i / sampleRate;
            float lfo = 0.6f + 0.4f * seno(2f * (float) Math.PI * 1f * t);
            float muestra = (seno(2f * (float) Math.PI * 60f * t)
                    + 0.6f * seno(2f * (float) Math.PI * 90f * t)) * lfo;
            out[i] = toSample(muestra * 0.22f);
        }
        return out;
    }

    /** Alarma de la cuenta final: sirena de dos barridos (600↔900 Hz, 1 s). */
    public static short[] finalAlarm(int sampleRate) {
        short[] sube = sweepBarra(sampleRate, 0.5f, 600f, 900f, 0.4f);
        short[] baja = sweepBarra(sampleRate, 0.5f, 900f, 600f, 0.4f);
        return concat(sube, baja);
    }

    /**
     * Latido de vida crítica (F4 fase 2, A11; loop): doble pulso grave
     * «lub-dub» de 65 Hz en un ciclo de 0.8 s (~75 pulsos/min). Sin
     * costura: cada pulso arranca en fase 0 con ataque de 2 ms y decae a
     * ~0 mucho antes del corte (el último termina en 0.37 s de 0.8 s), y
     * el fundido final deja la frontera en 0.
     */
    public static short[] heartbeat(int sampleRate) {
        float ciclo = 0.8f;
        float durPulso = 0.11f;
        int n = (int) (sampleRate * ciclo);
        short[] out = new short[n];
        // {inicio del pulso, amplitud}: el «dub» más suave que el «lub»
        float[][] pulsos = {{0f, 0.75f}, {0.26f, 0.55f}};
        for (int i = 0; i < n; i++) {
            float t = (float) i / sampleRate;
            float muestra = 0f;
            for (float[] pulso : pulsos) {
                float local = t - pulso[0];
                if (local < 0f || local > durPulso) {
                    continue;
                }
                float env = 1f - local / durPulso;
                muestra += pulso[1] * env * env
                        * seno(2f * (float) Math.PI * 65f * local);
            }
            out[i] = toSample(muestra * 0.5f);
        }
        return fade(out, sampleRate);
    }

    // ------------------------------------------------------------------
    // F4 fase 5 (contrato V6, doc 16 §6): SFX de los eventos M1-M9 y las
    // cuatro variantes de bonus. Mismos helpers que el resto del catálogo.
    // ------------------------------------------------------------------

    /** Ping de ruido (M1): campana breve de 1046 Hz con octava, 130 ms. */
    public static short[] noisePing(int sampleRate) {
        int n = (int) (sampleRate * 0.13f);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            float t = (float) i / sampleRate;
            float env = 1f - t / 0.13f;
            float muestra = seno(2f * (float) Math.PI * 1046f * t)
                    + 0.4f * seno(2f * (float) Math.PI * 2093f * t);
            out[i] = toSample(muestra * env * env * 0.28f);
        }
        return fade(out, sampleRate);
    }

    /**
     * Alarma de sobrecarga (M2): sirena más urgente que la final
     * (800→1250→800 Hz), 700 ms.
     */
    public static short[] surgeAlarm(int sampleRate) {
        short[] sube = sweepBarra(sampleRate, 0.35f, 800f, 1250f, 0.42f);
        short[] baja = sweepBarra(sampleRate, 0.35f, 1250f, 800f, 0.42f);
        return concat(sube, baja);
    }

    /** Ráfaga de sobrecarga (M2): arpegio ascendente de 4 notas, 240 ms. */
    public static short[] surgeBurst(int sampleRate) {
        return secuencia(sampleRate, 0.06f,
                new float[] {523f, 659f, 784f, 1047f}, 0.55f, false);
    }

    /** Marca de líder (M4): dos pitidos brillantes de 2093 Hz, 140 ms. */
    public static short[] leaderPing(int sampleRate) {
        short[] a = tono(sampleRate, 0.05f, 2093f, 2093f, 0.5f, false);
        short[] pausa = new short[(int) (sampleRate * 0.04f)];
        short[] b = tono(sampleRate, 0.05f, 2093f, 2093f, 0.5f, false);
        return concat(concat(a, pausa), b);
    }

    /** Esquiva (M9): whoosh de ruido con barrido 600→180 Hz, 180 ms. */
    public static short[] dashWhoosh(int sampleRate) {
        int n = (int) (sampleRate * 0.18f);
        Random ruido = new Random(23);
        short[] out = new short[n];
        float fase = 0f;
        for (int i = 0; i < n; i++) {
            float t = (float) i / sampleRate;
            float freq = 600f + (180f - 600f) * (t / 0.18f);
            fase += 2f * (float) Math.PI * freq / sampleRate;
            float env = 1f - t / 0.18f;
            float muestra = (ruido.nextFloat() * 2f - 1f) * 0.5f
                    + seno(fase) * 0.4f;
            out[i] = toSample(muestra * env * 0.6f);
        }
        return fade(out, sampleRate);
    }

    /** Fanfarria de premios (M8): arpegio ascendente de 5 notas, 400 ms. */
    public static short[] awards(int sampleRate) {
        return secuencia(sampleRate, 0.08f,
                new float[] {523f, 659f, 784f, 1047f, 1319f}, 0.6f, false);
    }

    /** Bonus de vida: dos notas cálidas ascendentes 523→784 Hz, 220 ms. */
    public static short[] bonusHealth(int sampleRate) {
        return secuencia(sampleRate, 0.11f, new float[] {523f, 784f}, 0.45f, false);
    }

    /** Bonus de propulsor: carrera ascendente rápida 660→880→1100 Hz. */
    public static short[] bonusBooster(int sampleRate) {
        return secuencia(sampleRate, 0.05f,
                new float[] {660f, 880f, 1100f}, 0.45f, false);
    }

    /**
     * Bonus de supercargador: golpe cuadrado grave→agudo 220→880 Hz más la
     * nota sostenida, 260 ms.
     */
    public static short[] bonusSupercharger(int sampleRate) {
        short[] golpe = sweepBarra(sampleRate, 0.13f, 220f, 880f, 0.5f);
        short[] nota = tono(sampleRate, 0.13f, 880f, 880f, 0.4f, true);
        return concat(golpe, nota);
    }

    /** Bonus de camuflaje: descenso suave y breve 880→440 Hz, 200 ms. */
    public static short[] bonusCamouflage(int sampleRate) {
        return tono(sampleRate, 0.2f, 880f, 440f, 0.3f, false);
    }

    /** Tono (seno o barra) con barrido de {@code fromHz} a {@code toHz}. */
    private static short[] tono(int sampleRate, float seconds,
            float fromHz, float toHz, float amplitude, boolean square) {
        int n = (int) (sampleRate * seconds);
        short[] out = new short[n];
        float fase = 0f;
        for (int i = 0; i < n; i++) {
            float t = (float) i / sampleRate;
            float freq = fromHz + (toHz - fromHz) * (t / seconds);
            fase += 2f * (float) Math.PI * freq / sampleRate;
            float onda = square ? barra(fase) : seno(fase);
            out[i] = toSample(onda * amplitude);
        }
        return fade(out, sampleRate);
    }

    /** Secuencia de notas encadenadas, cada una con envolvente propia. */
    private static short[] secuencia(int sampleRate, float noteSeconds,
            float[] notasHz, float amplitude, boolean square) {
        short[] out = new short[(int) (sampleRate * noteSeconds * notasHz.length)];
        for (int k = 0; k < notasHz.length; k++) {
            short[] nota = tono(sampleRate, noteSeconds, notasHz[k], notasHz[k],
                    amplitude, square);
            System.arraycopy(nota, 0, out, k * nota.length, nota.length);
        }
        return out;
    }

    /** Une dos señales (para construir sonidos de varias partes). */
    private static short[] concat(short[] a, short[] b) {
        short[] out = new short[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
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
