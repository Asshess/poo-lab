package ve.ucab.crystalheist.client;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Menú de ajustes y pausa local (F4 fase 4, A4, {@code docs/PROMPT-F4.md}):
 * volumen master / música / SFX, silencio, pantalla completa y «ver
 * controles». Modal sobre la vista que lo abrió (menú principal o, con ESC,
 * la partida online): no pausa el servidor (el servidor manda), solo el menú.
 *
 * <p>La lógica vive en {@link SettingsForm} y {@link ControlsHelp} (probadas
 * sin libGDX); esta clase solo las dibuja y traduce teclas. Al cerrar guarda
 * la mezcla en {@code audio.properties} (vía {@link AudioMixer#save}) e
 * intenta aplicar la pantalla completa; un fallo de gráficos o de disco no
 * rompe el cierre (se loguea y se sigue).</p>
 *
 * <p>Teclado: ↑/↓ o TAB mueven; ←/→ ajustan el volumen o conmutan silencio /
 * pantalla completa; ENTER en «Ver controles» muestra la lista de teclas y
 * «Listo» cierra; ESC cierra.</p>
 */
public final class SettingsView implements InputProcessor {

    private static final Logger LOG = Logger.getLogger(SettingsView.class.getName());

    /** Ancho de la barra de volumen, en píxeles. */
    private static final float BAR_WIDTH = 220f;
    /** Alto de la barra de volumen, en píxeles. */
    private static final float BAR_HEIGHT = 14f;

    private final AudioMixer mixer;
    private final Runnable onClose;
    private final SettingsForm form;
    private SpriteBatch batch;
    private BitmapFont font;
    private Texture whiteSprite;
    private boolean showingControls;
    private boolean closed;

    /**
     * @param mixer   mezcla cuyos volúmenes se editan y se guardan (no null)
     * @param onClose se llama al cerrar (la vista dueño se deshace de ella)
     */
    public SettingsView(AudioMixer mixer, Runnable onClose) {
        if (mixer == null) {
            throw new NullPointerException("mixer no puede ser null");
        }
        if (onClose == null) {
            throw new NullPointerException("onClose no puede ser null");
        }
        this.mixer = mixer;
        this.onClose = onClose;
        this.form = new SettingsForm(mixer);
    }

    /** Crea los recursos GL, sincroniza la pantalla completa y toma el teclado. */
    public void create() {
        this.batch = new SpriteBatch();
        this.font = new BitmapFont();
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixmap.setColor(Color.WHITE);
        pixmap.fill();
        this.whiteSprite = new Texture(pixmap);
        pixmap.dispose();
        // sincroniza el estado real de pantalla completa con el formulario
        try {
            form.setFullscreen(Gdx.graphics.isFullscreen());
        } catch (RuntimeException e) {
            // sin ventana aún (raro): se queda en ventana
        }
        Gdx.input.setInputProcessor(this);
    }

    /** Dibuja el menú de ajustes (o la pantalla de controles). */
    public void render() {
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        Gdx.gl.glClearColor(GameView.Palette.BG.r, GameView.Palette.BG.g,
                GameView.Palette.BG.b, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        batch.begin();
        if (showingControls) {
            renderControls(w, h);
        } else {
            renderMenu(w, h);
        }
        batch.end();
    }

    private void renderMenu(int w, int h) {
        font.setColor(GameView.Palette.WHITE);
        font.draw(batch, "CRYSTAL HEIST", 24, h - 30);
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "Ajustes", 24, h - 54);

        float y = h - 96f;
        float labelX = 60f;
        y = drawVolumeRow("Volumen general", SettingsForm.Field.VOLUME_MASTER, labelX, y);
        y = drawVolumeRow("Volumen música", SettingsForm.Field.VOLUME_MUSIC, labelX, y);
        y = drawVolumeRow("Volumen efectos", SettingsForm.Field.VOLUME_SFX, labelX, y);

        y = drawToggleRow("Silencio", form.muted() ? "SÍ" : "NO",
                SettingsForm.Field.MUTE, labelX, y);
        y = drawToggleRow("Pantalla completa", form.fullscreen() ? "SÍ" : "NO",
                SettingsForm.Field.FULLSCREEN, labelX, y);
        y = drawActionRow("Ver controles", SettingsForm.Field.CONTROLS, labelX, y);
        y = drawActionRow("Listo", SettingsForm.Field.DONE, labelX, y);

        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "↑/↓ elegir   ←/→ ajustar   ENTER acción   ESC volver", 24, 30);
    }

    /** Fila de volumen: etiqueta, barra rellena y porcentaje. */
    private float drawVolumeRow(String label, SettingsForm.Field field, float x, float y) {
        boolean selected = form.field() == field;
        int percent = form.volumePercent(field);
        font.setColor(selected ? GameView.Palette.GLOW : GameView.Palette.WHITE);
        font.draw(batch, label, x, y);
        float barX = x + 200f;
        float barY = y - BAR_HEIGHT + 3f;
        // marco + fondo de la barra
        batch.setColor(GameView.Palette.WALL_TOP);
        batch.draw(whiteSprite, barX - 1, barY - 1, BAR_WIDTH + 2, BAR_HEIGHT + 2);
        batch.setColor(GameView.Palette.BG);
        batch.draw(whiteSprite, barX, barY, BAR_WIDTH, BAR_HEIGHT);
        // relleno proporcional al volumen
        float fill = BAR_WIDTH * percent / 100f;
        batch.setColor(selected ? GameView.Palette.GLOW : GameView.Palette.WHITE);
        batch.draw(whiteSprite, barX, barY, fill, BAR_HEIGHT);
        font.setColor(selected ? GameView.Palette.GLOW : GameView.Palette.WALL_TOP);
        font.draw(batch, percent + " %", barX + BAR_WIDTH + 12f, y);
        return y - 34f;
    }

    /** Fila de opción conmutables (silencio / pantalla completa). */
    private float drawToggleRow(String label, String value, SettingsForm.Field field,
            float x, float y) {
        boolean selected = form.field() == field;
        font.setColor(selected ? GameView.Palette.GLOW : GameView.Palette.WHITE);
        font.draw(batch, label, x, y);
        font.setColor(selected ? GameView.Palette.GLOW : GameView.Palette.WALL_TOP);
        font.draw(batch, value, x + 320f, y);
        if (selected) {
            font.setColor(GameView.Palette.WALL_TOP);
            font.draw(batch, "←/→", x + 380f, y);
        }
        return y - 34f;
    }

    /** Fila de acción (ver controles / listo). */
    private float drawActionRow(String label, SettingsForm.Field field, float x, float y) {
        boolean selected = form.field() == field;
        font.setColor(selected ? GameView.Palette.GLOW : GameView.Palette.WHITE);
        font.draw(batch, (selected ? "▸ " : "   ") + label, x, y);
        return y - 34f;
    }

    /** Pantalla de controles (F4 fase 4, {@code 07} §6). */
    private void renderControls(int w, int h) {
        font.setColor(GameView.Palette.WHITE);
        font.draw(batch, "Controles", 24, h - 54);
        float y = h - 100f;
        for (ControlsHelp.Control c : ControlsHelp.controls()) {
            font.setColor(GameView.Palette.GLOW);
            font.draw(batch, c.keys(), 80f, y);
            font.setColor(GameView.Palette.WHITE);
            font.draw(batch, c.action(), 320f, y);
            y -= 30f;
        }
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "ENTER o ESC vuelven al menú de ajustes", 24, 30);
    }

    /**
     * Guarda la mezcla, aplica la pantalla completa deseada y avisa al dueño
     * para que deshaga esta vista. Idempotente.
     */
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            mixer.save(Path.of(AudioMixer.FILE_NAME));
        } catch (IOException e) {
            LOG.log(Level.WARNING, "ajustes: no se pudo guardar " + AudioMixer.FILE_NAME, e);
        }
        applyFullscreen();
        if (Gdx.input.getInputProcessor() == this) {
            Gdx.input.setInputProcessor(null);
        }
        disposeResources();
        onClose.run();
    }

    /** Aplica la pantalla completa del formulario (mejor esfuerzo). */
    private void applyFullscreen() {
        try {
            boolean wanted = form.fullscreen();
            if (wanted != Gdx.graphics.isFullscreen()) {
                if (wanted) {
                    Gdx.graphics.setFullscreenMode(Gdx.graphics.getDisplayMode());
                } else {
                    Gdx.graphics.setWindowedMode(DesktopLauncher.WINDOW_WIDTH,
                            DesktopLauncher.WINDOW_HEIGHT);
                }
            }
        } catch (RuntimeException e) {
            // el entorno puede no soportar cambiar el modo de vídeo: se loguea
            // y el juego sigue en su modo actual
            LOG.log(Level.WARNING, "ajustes: no se pudo cambiar pantalla completa", e);
        }
    }

    /** Libera los recursos GL (idempotente). */
    private void disposeResources() {
        if (batch != null) {
            batch.dispose();
            font.dispose();
            whiteSprite.dispose();
            batch = null;
            font = null;
            whiteSprite = null;
        }
    }

    /** Libera recursos por si el dueño la deshace sin llamar a {@link #close()}. */
    public void dispose() {
        if (!closed) {
            close();
        } else {
            disposeResources();
        }
    }

    // ------------------------------------------------------------------
    // InputProcessor
    // ------------------------------------------------------------------

    /**
     * Navegación de ajustes: flechas y Tab mueven campos, izquierda/derecha
     * ajustan el valor, Enter abre la lista de controles (Escape/Enter la
     * cierran) o cierra el menú en «Hecho», y Escape cierra.
     *
     * @return {@code true} si la tecla la consumió esta pantalla
     */
    @Override
    public boolean keyDown(int keycode) {
        if (showingControls) {
            if (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.ENTER
                    || keycode == Input.Keys.NUMPAD_ENTER) {
                showingControls = false;
            }
            return true;
        }
        switch (keycode) {
            case Input.Keys.ESCAPE -> close();
            case Input.Keys.UP -> form.moveField(-1);
            case Input.Keys.DOWN, Input.Keys.TAB -> form.moveField(1);
            case Input.Keys.LEFT -> form.adjust(-1);
            case Input.Keys.RIGHT -> form.adjust(1);
            case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> {
                if (form.field() == SettingsForm.Field.CONTROLS) {
                    showingControls = true;
                } else if (form.field() == SettingsForm.Field.DONE) {
                    close();
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /**
     * Consume todo texto tecleado: el menú no tiene campos de texto libre.
     *
     * @return siempre {@code true}
     */
    @Override
    public boolean keyTyped(char character) {
        return true;
    }

    /** No se usa: el menú de ajustes se opera con pulsaciones de navegación. */
    @Override
    public boolean keyUp(int keycode) {
        return false;
    }

    /** No se usa: esta pantalla se opera solo con teclado. */
    @Override
    public boolean touchDown(int screenX, int screenY, int pointer, int button) {
        return false;
    }

    /** No se usa: esta pantalla se opera solo con teclado. */
    @Override
    public boolean touchUp(int screenX, int screenY, int pointer, int button) {
        return false;
    }

    /** No se usa: esta pantalla se opera solo con teclado. */
    @Override
    public boolean touchDragged(int screenX, int screenY, int pointer) {
        return false;
    }

    /** No se usa: esta pantalla se opera solo con teclado. */
    @Override
    public boolean touchCancelled(int screenX, int screenY, int pointer, int button) {
        return false;
    }

    /** No se usa: esta pantalla se opera solo con teclado. */
    @Override
    public boolean mouseMoved(int screenX, int screenY) {
        return false;
    }

    /** No se usa: esta pantalla se opera solo con teclado. */
    @Override
    public boolean scrolled(float amountX, float amountY) {
        return false;
    }
}