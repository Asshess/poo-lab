package ve.ucab.crystalheist.client;

/**
 * Estado y lógica del menú de ajustes (F4 fase 4, A4, {@code
 * docs/PROMPT-F4.md}): volumen master / música / SFX por pasos, silencio,
 * pantalla completa y «ver controles». Clase <b>pura</b> (sin libGDX) para
 * probarla en JUnit (mismo patrón que {@link RoomMenuForm} y {@link
 * ConnectForm}).
 *
 * <p>El {@link AudioMixer} inyectado es la fuente de verdad de los volúmenes
 * (él ya aplasta a {@code [0,1]} y persiste en {@code audio.properties}); el
 * formulario solo los mueve por pasos y conmuta silencio. La pantalla completa
 * es un booleano deseado que la vista aplica con libGDX (aquí no se toca
 * {@code Gdx}). «Ver controles» y «Listo» son opciones de acción: las
 * interpreta la vista.</p>
 */
public final class SettingsForm {

    /** Opciones navegables del menú de ajustes, en orden. */
    public enum Field {
        /** Volumen general. */
        VOLUME_MASTER,
        /** Volumen de la música. */
        VOLUME_MUSIC,
        /** Volumen de los efectos de sonido. */
        VOLUME_SFX,
        /** Silencio (conmuta). */
        MUTE,
        /** Pantalla completa (conmuta). */
        FULLSCREEN,
        /** Ver los controles del juego. */
        CONTROLS,
        /** Guardar y cerrar el menú. */
        DONE
    }

    /** Paso de volumen por pulsación (10 %). */
    public static final float VOLUME_STEP = 0.1f;

    private final AudioMixer audio;
    private Field field = Field.VOLUME_MASTER;
    private boolean fullscreen;

    /**
     * @param audio mezclador cuya fuente de verdad son los volúmenes (no null)
     */
    public SettingsForm(AudioMixer audio) {
        if (audio == null) {
            throw new NullPointerException("audio no puede ser null");
        }
        this.audio = audio;
    }

    /** @return la opción seleccionada. */
    public Field field() {
        return field;
    }

    /**
     * Mueve la opción seleccionada (arriba/abajo/TAB), dando la vuelta.
     *
     * @param delta +1 o −1
     */
    public void moveField(int delta) {
        Field[] fields = Field.values();
        field = fields[Math.floorMod(field.ordinal() + delta, fields.length)];
    }

    /**
     * Selecciona una opción concreta (lo usan los tests).
     *
     * @param next opción a seleccionar
     */
    public void selectField(Field next) {
        this.field = next;
    }

    /**
     * Ajusta la opción seleccionada con ←/→: los volúmenes cambian un paso
     * {@link #VOLUME_STEP}; silencio y pantalla completa conmutan (el signo da
     * igual). CONTROLS y DONE no ajustan nada (son acciones de la vista).
     *
     * @param delta +1 (derecha) o −1 (izquierda)
     */
    public void adjust(int delta) {
        switch (field) {
            case VOLUME_MASTER -> audio.setMaster(audio.master() + delta * VOLUME_STEP);
            case VOLUME_MUSIC -> audio.setMusic(audio.music() + delta * VOLUME_STEP);
            case VOLUME_SFX -> audio.setSfx(audio.sfx() + delta * VOLUME_STEP);
            case MUTE -> audio.toggleMute();
            case FULLSCREEN -> fullscreen = !fullscreen;
            case CONTROLS, DONE -> {
                // acciones: las gestiona la vista
            }
        }
    }

    /** @return el volumen master [0,1] (fuente: {@link AudioMixer}). */
    public float master() {
        return audio.master();
    }

    /** @return el volumen de música [0,1]. */
    public float music() {
        return audio.music();
    }

    /** @return el volumen de SFX [0,1]. */
    public float sfx() {
        return audio.sfx();
    }

    /** @return true si el audio está en silencio. */
    public boolean muted() {
        return audio.isMuted();
    }

    /** @return true si se desea pantalla completa. */
    public boolean fullscreen() {
        return fullscreen;
    }

    /**
     * Fija el estado de pantalla completa deseado (la vista lo sincroniza con
     * {@code Gdx.graphics} al abrir el menú).
     *
     * @param value true para pantalla completa
     */
    public void setFullscreen(boolean value) {
        this.fullscreen = value;
    }

    /**
     * @param volumeField campo de volumen (master/música/SFX)
     * @return el volumen de ese campo como entero 0..100 (para dibujar la barra)
     */
    public int volumePercent(Field volumeField) {
        float v = switch (volumeField) {
            case VOLUME_MASTER -> audio.master();
            case VOLUME_MUSIC -> audio.music();
            case VOLUME_SFX -> audio.sfx();
            default -> throw new IllegalArgumentException("no es un campo de volumen: " + volumeField);
        };
        return Math.round(v * 100f);
    }

    /**
     * @return una etiqueta legible de la opción actual (para la vista y los
     *         mensajes de ayuda)
     */
    public String fieldLabel() {
        return switch (field) {
            case VOLUME_MASTER -> "Volumen general";
            case VOLUME_MUSIC -> "Volumen música";
            case VOLUME_SFX -> "Volumen efectos";
            case MUTE -> "Silencio";
            case FULLSCREEN -> "Pantalla completa";
            case CONTROLS -> "Ver controles";
            case DONE -> "Listo";
        };
    }
}