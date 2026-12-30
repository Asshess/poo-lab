package ve.ucab.crystalheist.client;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.net.GameEventMsg;

/**
 * Motor de audio del cliente (F4): carga los SFX y las pistas sintetizadas
 * ({@link SfxSynth} y {@link MusicSynth}, generados por
 * {@code dev/SfxGenerator}), aplica los volúmenes de {@link AudioMixer} y
 * reproduce las cues de {@link SfxMap}. Es la única clase de F4 que toca
 * {@code Gdx.audio} (pegamento); la lógica (mapeo, mezcla, síntesis) vive
 * en clases puras testeables.
 *
 * <p>Mezcla (doc {@code 06} §6.3): durante la cuenta final la música de
 * partida baja al {@value #COUNTDOWN_DUCK} y sube la capa intensa
 * ({@code final_loop}). Los ambientes (zumbido del Núcleo, persecución de
 * guardias) son loops por proximidad que gestiona {@link #updateAmbient}:
 * las vistas calculan los dos booleanos cada fotograma.</p>
 *
 * <p>Ciclo de vida: lo crea {@link MainView} (dura toda la ventana), lo
 * pasa a las vistas por {@code setAudio} y lo libera en {@code dispose}.
 * Si no hay dispositivo de audio, {@link MainView} lo deja a {@code null}
 * y el juego sigue en silencio.</p>
 */
public final class GameAudio {

    /** Pistas de música de fondo (mutuamente excluyentes). */
    public enum MusicTrack {
        /** Sin música. */
        NONE,
        /** Menús, lobby y sala de espera. */
        MENU,
        /** Partida en curso. */
        MATCH
    }

    /** Rebaja de la música de partida en la cuenta final (doc 06 §6.3: 40 %). */
    public static final float COUNTDOWN_DUCK = 0.4f;

    /**
     * Radio (en casillas) para el zumbido ambiente del Núcleo. Constante
     * de display del cliente (como las de {@link FogOfWar}): el servidor no
     * la conoce.
     */
    public static final float CORE_HUM_RADIUS_TILES = 6f;

    /**
     * Radio (en casillas) para el loop de persecución de guardias: solo
     * suena si hay un guardia persiguiendo cerca del héroe local.
     */
    public static final float CHASE_LOOP_RADIUS_TILES = 10f;

    private final AudioMixer mixer;
    private final Map<String, Sound> sounds = new LinkedHashMap<>();
    private final Map<MusicTrack, Music> musics = new EnumMap<>(MusicTrack.class);
    private Music finalMusic;
    private MusicTrack current = MusicTrack.NONE;
    private boolean ducked;
    /**
     * Manjadores de los loops ambiente (API de audio de libGDX 1.14:
     * {@code long}, sin {@code SoundId}); {@code null} = loop inactivo.
     */
    private Long humHandle;
    private Long chaseHandle;
    /** Loop del latido de vida crítica (A11, F4 fase 2). */
    private Long heartbeatHandle;

    /**
     * Carga todos los SFX ({@link SfxMap#SFX_NAMES}) y las tres pistas.
     * Lanza si falta un recurso o no hay audio ({@link MainView} lo
     * atrapa y deja el juego en silencio).
     */
    public GameAudio(AudioMixer mixer) {
        this.mixer = mixer;
        for (String name : SfxMap.SFX_NAMES) {
            sounds.put(name, Gdx.audio.newSound(Gdx.files.internal("sfx/" + name + ".wav")));
        }
        musics.put(MusicTrack.MENU,
                Gdx.audio.newMusic(Gdx.files.internal("music/menu_loop.wav")));
        musics.put(MusicTrack.MATCH,
                Gdx.audio.newMusic(Gdx.files.internal("music/match_loop.wav")));
        finalMusic = Gdx.audio.newMusic(Gdx.files.internal("music/final_loop.wav"));
    }

    /** Reproduce una cue; {@code null} o volumen efectivo ~0 no gastan canal. */
    public void play(SfxMap.SfxCue cue) {
        if (cue == null) {
            return;
        }
        float vol = mixer.effectiveSfx() * cue.volume();
        if (vol <= 0.003f) {
            return;
        }
        Sound s = sounds.get(cue.name());
        if (s != null) {
            // API 1.14: play(volumen, pitch, paneo); el manjador se ignora
            // (one-shot, sin referencia que guardar).
            s.play(vol, cue.pitch(), 0f);
        }
    }

    /** Reproduce el SFX de un evento de red ({@link SfxMap#eventCue}). */
    public void playEvent(GameEventMsg e, int carried) {
        play(SfxMap.eventCue(e, carried));
    }

    /** Reproduce el SFX de un evento de dominio ({@link SfxMap#domainCue}). */
    public void playDomain(GameEvent event, int carried) {
        play(SfxMap.domainCue(event, carried));
    }

    /** Reproduce un botón de interfaz ({@link SfxMap.UiCue}). */
    public void playUi(SfxMap.UiCue cue) {
        play(cue.cue());
    }

    /** Reproduce un SFX suelto por nombre (disparo detectado por proyectiles). */
    public void playNamed(String name) {
        play(SfxMap.SfxCue.of(name));
    }

    /**
     * Cambia la música de fondo (MENU/MATCH son excluyentes; NONE corta).
     * Si hay una cuenta final activa (ducking), la pista de partida se
     * relanza rebajada.
     */
    public void playMusic(MusicTrack track) {
        if (track == current) {
            return;
        }
        Music prev = musics.get(current);
        if (prev != null) {
            prev.stop();
        }
        current = track;
        Music m = musics.get(track);
        if (m != null) {
            m.setLooping(true);
            m.setVolume(mixer.effectiveMusic() * (ducked ? COUNTDOWN_DUCK : 1f));
            m.play();
        }
    }

    /**
     * Cuenta final: rebaja la música de partida al {@value #COUNTDOWN_DUCK}
     * y sube la capa intensa en loop (doc 06 §6.3). Al apagarla restaura
     * el volumen y corta la capa.
     */
    public void setCountdownDucking(boolean on) {
        if (on == ducked) {
            return;
        }
        ducked = on;
        Music match = musics.get(MusicTrack.MATCH);
        if (match != null && current == MusicTrack.MATCH && match.isPlaying()) {
            match.setVolume(mixer.effectiveMusic() * (on ? COUNTDOWN_DUCK : 1f));
        }
        if (on) {
            finalMusic.setLooping(true);
            finalMusic.setVolume(mixer.effectiveMusic());
            finalMusic.play();
        } else {
            finalMusic.stop();
        }
    }

    /**
     * Ambientes por proximidad (loops gestionados aquí; las vistas calculan
     * los booleanos cada fotograma con el snapshot/mundo): zumbido del
     * Núcleo y persecución de guardias cercana.
     */
    public void updateAmbient(boolean nearCore, boolean guardChaseNear) {
        updateLoop(sounds.get("core_hum"), nearCore, humHandle, 0.7f, v -> humHandle = v);
        updateLoop(sounds.get("guard_chase"), guardChaseNear, chaseHandle, 0.8f,
                v -> chaseHandle = v);
    }

    /**
     * Latido de vida crítica (F4 fase 2, A11): loop grave mientras la vida
     * del héroe local esté por debajo del umbral ({@link Vignette#HP_THRESHOLD},
     * lo calcula la vista cada fotograma). Mismo patrón que los ambientes.
     */
    public void updateHeartbeat(boolean lowHp) {
        updateLoop(sounds.get("heartbeat"), lowHp, heartbeatHandle, 0.9f,
                v -> heartbeatHandle = v);
    }

    private void updateLoop(Sound sound, boolean want, Long active, float factor,
            java.util.function.Consumer<Long> setter) {
        float vol = mixer.effectiveSfx() * factor;
        if (want && active == null && vol > 0.003f && sound != null) {
            setter.accept(sound.loop(vol, 1f, 0f));
        } else if (!want && active != null) {
            sound.stop(active);
            setter.accept(null);
        }
    }

    /** Corta todo y libera los recursos de audio. */
    public void dispose() {
        setCountdownDucking(false);
        Sound hum = sounds.get("core_hum");
        if (hum != null && humHandle != null) {
            hum.stop(humHandle);
        }
        humHandle = null;
        Sound chase = sounds.get("guard_chase");
        if (chase != null && chaseHandle != null) {
            chase.stop(chaseHandle);
        }
        chaseHandle = null;
        Sound heartbeat = sounds.get("heartbeat");
        if (heartbeat != null && heartbeatHandle != null) {
            heartbeat.stop(heartbeatHandle);
        }
        heartbeatHandle = null;
        for (Music m : musics.values()) {
            m.stop();
            m.dispose();
        }
        finalMusic.stop();
        finalMusic.dispose();
        for (Sound s : sounds.values()) {
            s.dispose();
        }
        musics.clear();
        sounds.clear();
    }
}