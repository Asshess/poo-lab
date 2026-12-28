package ve.ucab.crystalheist.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Mezclador de audio del cliente (F4, {@code docs/PROMPT-F4.md} fase 1):
 * volúmenes master / música / SFX + silencio. Clase <b>pura</b> (sin
 * libGDX): testeable y estable; {@link GameAudio} aplica sus volúmenes
 * efectivos al reproducir.
 *
 * <p>Persistencia: {@value #FILE_NAME} en el directorio de trabajo (la
 * misma convención que {@code client.properties}). Claves: {@code master},
 * {@code music}, {@code sfx} (float 0..1) y {@code muted} (boolean). Un
 * archivo ausente o corrupto cae a los defaults — la configuración de
 * audio nunca rompe el arranque.</p>
 */
public final class AudioMixer {

    /** Nombre del archivo de configuración (junto a {@code client.properties}). */
    public static final String FILE_NAME = "audio.properties";

    /** Volumen master por defecto. */
    public static final float DEFAULT_MASTER = 0.8f;
    /** Volumen de música por defecto (por debajo de los SFX). */
    public static final float DEFAULT_MUSIC = 0.55f;
    /** Volumen de SFX por defecto. */
    public static final float DEFAULT_SFX = 0.9f;

    private float master;
    private float music;
    private float sfx;
    private boolean muted;

    /** Defaults de fábrica (sin mutar). */
    public AudioMixer() {
        this.master = DEFAULT_MASTER;
        this.music = DEFAULT_MUSIC;
        this.sfx = DEFAULT_SFX;
        this.muted = false;
    }

    /** Fija el volumen master (se aplasta a [0,1]). */
    public void setMaster(float value) {
        this.master = clamp01(value);
    }

    /** Fija el volumen de música (se aplasta a [0,1]). */
    public void setMusic(float value) {
        this.music = clamp01(value);
    }

    /** Fija el volumen de SFX (se aplasta a [0,1]). */
    public void setSfx(float value) {
        this.sfx = clamp01(value);
    }

    /** @return volumen master [0,1]. */
    public float master() {
        return master;
    }

    /** @return volumen de música [0,1]. */
    public float music() {
        return music;
    }

    /** @return volumen de SFX [0,1]. */
    public float sfx() {
        return sfx;
    }

    /** Activa o desactiva el silencio. */
    public void setMuted(boolean value) {
        this.muted = value;
    }

    /** @return true si el audio está en silencio. */
    public boolean isMuted() {
        return muted;
    }

    /** Conmuta el silencio. */
    public void toggleMute() {
        this.muted = !this.muted;
    }

    /** @return volumen efectivo de la música (master × música; 0 en mute). */
    public float effectiveMusic() {
        return muted ? 0f : master * music;
    }

    /** @return volumen efectivo de los SFX (master × SFX; 0 en mute). */
    public float effectiveSfx() {
        return muted ? 0f : master * sfx;
    }

    /** @return el estado como {@link Properties} (para persistir o testear). */
    public Properties toProperties() {
        Properties p = new Properties();
        p.setProperty("master", Float.toString(master));
        p.setProperty("music", Float.toString(music));
        p.setProperty("sfx", Float.toString(sfx));
        p.setProperty("muted", Boolean.toString(muted));
        return p;
    }

    /**
     * Construye un mezclador desde propiedades; los valores ausentes o
     * inválidos caen a los defaults (nunca lanza).
     */
    public static AudioMixer fromProperties(Properties p) {
        AudioMixer m = new AudioMixer();
        m.master = parseFloat(p, "master", DEFAULT_MASTER);
        m.music = parseFloat(p, "music", DEFAULT_MUSIC);
        m.sfx = parseFloat(p, "sfx", DEFAULT_SFX);
        m.muted = Boolean.parseBoolean(p.getProperty("muted", "false").trim());
        return m;
    }

    /**
     * Carga el mezclador desde {@code file}; si no existe o está corrupto,
     * defaults (el audio no puede romper el arranque del cliente).
     */
    public static AudioMixer load(Path file) {
        Properties p = new Properties();
        if (file != null && Files.isRegularFile(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                p.load(in);
            } catch (IOException e) {
                return new AudioMixer();
            }
        }
        return fromProperties(p);
    }

    /** Guarda el estado en {@code file} (crea el directorio si falta). */
    public void save(Path file) throws IOException {
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (OutputStream out = Files.newOutputStream(file)) {
            toProperties().store(out, "Crystal Heist — mezcla de audio (F4)");
        }
    }

    private static float parseFloat(Properties p, String key, float fallback) {
        String raw = p.getProperty(key);
        if (raw == null) {
            return fallback;
        }
        try {
            float v = Float.parseFloat(raw.trim());
            // "NaN" parsea sin lanzar y se colaría en los volúmenes
            // (NaN × anything = NaN); a un valor inservible le sigue el
            // default, igual que a uno no numérico.
            if (Float.isNaN(v)) {
                return fallback;
            }
            return clamp01(v);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static float clamp01(float v) {
        if (v < 0f) {
            return 0f;
        }
        return Math.min(v, 1f);
    }
}