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
import java.util.function.Consumer;
import ve.ucab.crystalheist.net.ConnectionTarget;

/**
 * Pantalla de conexión Online/LAN ({@code docs/PROMPT-F2.md}, tareas 2.13 y
 * 2.14): destino (servidor público, local u otra IP), campos de host, puerto
 * y clave, y botón CONECTAR. La lógica vive en {@link ConnectForm} (probada
 * sin libGDX); esta clase solo la dibuja y traduce las teclas.
 *
 * <p>Teclado: flechas ↑/↓ o TAB cambian de campo; ←/→ cambian destino (o de
 * campo fuera del selector); se escribe directamente sobre el campo activo;
 * Retroceso borra; ENTER valida y conecta; ESC sale.</p>
 */
public final class ConnectView implements InputProcessor {

    private static final ConnectionTarget.Mode[] MODES = ConnectionTarget.Mode.values();

    private final LauncherConfig base;
    private final Consumer<LauncherConfig> onConnect;
    private final ConnectForm form;
    private SpriteBatch batch;
    private BitmapFont font;
    private Texture whiteSprite;
    private String error;

    /**
     * @param base configuración de arranque (valores del servidor público)
     * @param onConnect se llama con la configuración resuelta al confirmar
     */
    public ConnectView(LauncherConfig base, Consumer<LauncherConfig> onConnect) {
        this.base = base;
        this.onConnect = onConnect;
        this.form = new ConnectForm(base);
    }

    /** Crea los recursos GL y toma el teclado. */
    public void create() {
        this.batch = new SpriteBatch();
        this.font = new BitmapFont();
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixmap.setColor(Color.WHITE);
        pixmap.fill();
        this.whiteSprite = new Texture(pixmap);
        pixmap.dispose();
        Gdx.input.setInputProcessor(this);
    }

    /** Dibuja el formulario (768×448, misma paleta que el resto). */
    public void render() {
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        Gdx.gl.glClearColor(GameView.Palette.BG.r, GameView.Palette.BG.g,
                GameView.Palette.BG.b, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        batch.begin();
        font.setColor(GameView.Palette.WHITE);
        font.draw(batch, "CRYSTAL HEIST", 16, h - 26);
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "Conectar (Online / LAN)", 16, h - 50);
        font.setColor(GameView.Palette.WALL_TOP);
        font.draw(batch, "Jugador: " + base.name()
                + (base.hasSimulatedLag() ? "   Latencia simulada: " + base.lagMillis() + " ms" : ""),
                16, h - 68);

        // selector de destino: 3 tarjetas
        float cardW = 220f;
        float cardH = 44f;
        float gap = 18f;
        float totalW = MODES.length * cardW + (MODES.length - 1) * gap;
        float firstX = (w - totalW) / 2f;
        float cardY = h - 124;
        boolean targetSelected = form.field() == ConnectForm.Field.TARGET;
        for (int i = 0; i < MODES.length; i++) {
            float x = firstX + i * (cardW + gap);
            boolean active = MODES[i] == form.mode();
            batch.setColor(active ? GameView.Palette.GLOW
                    : (targetSelected ? GameView.Palette.WALL_TOP : GameView.Palette.WALL));
            batch.draw(whiteSprite, x - 2, cardY - 2, cardW + 4, cardH + 4);
            batch.setColor(GameView.Palette.BG);
            batch.draw(whiteSprite, x, cardY, cardW, cardH);
            font.setColor(active ? GameView.Palette.GLOW : GameView.Palette.WALL_TOP);
            font.draw(batch, ConnectForm.modeLabel(MODES[i]), x + 12, cardY + cardH - 18);
            font.setColor(GameView.Palette.WALL_TOP);
            String hint = switch (MODES[i]) {
                case PUBLIC -> form.publicHost();
                case LOCAL -> "esta PC (localhost)";
                case OTHER -> "IP o host escrito a mano";
            };
            font.draw(batch, hint, x + 12, cardY + cardH - 34);
        }

        // filas de campos
        float rowX = 8f;
        float rowW = w - 16f;
        float rowH = 30f;
        drawFieldRow("Servidor", hostDisplay(), ConnectForm.Field.HOST,
                rowX, h - 178, rowW, rowH, hostEditable());
        drawFieldRow("Puerto", form.portInput(), ConnectForm.Field.PORT,
                rowX, h - 214, rowW, rowH, true);
        String keyDisplay = form.keyInput().isEmpty() ? "(vacía)" : form.keyInput();
        drawFieldRow("Clave", keyDisplay, ConnectForm.Field.KEY,
                rowX, h - 250, rowW, rowH, true);

        // botón CONECTAR
        float btnW = 190f;
        float btnH = 36f;
        float btnX = (w - btnW) / 2f;
        float btnY = 84f;
        boolean connectSelected = form.field() == ConnectForm.Field.CONNECT;
        batch.setColor(connectSelected ? GameView.Palette.GLOW : GameView.Palette.WALL_TOP);
        batch.draw(whiteSprite, btnX - 2, btnY - 2, btnW + 4, btnH + 4);
        batch.setColor(connectSelected ? GameView.Palette.WALL : GameView.Palette.BG);
        batch.draw(whiteSprite, btnX, btnY, btnW, btnH);
        font.setColor(connectSelected ? GameView.Palette.GLOW : GameView.Palette.WHITE);
        font.draw(batch, "CONECTAR (ENTER)", btnX + 30, btnY + 23);

        if (error != null) {
            font.setColor(GameView.Palette.GUARD);
            font.draw(batch, error, 16, 66);
        }
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "Flechas / TAB: campo     ENTER: conectar     ESC: salir",
                16, 28);
        batch.end();
    }

    private boolean hostEditable() {
        return form.mode() == ConnectionTarget.Mode.OTHER;
    }

    private String hostDisplay() {
        if (form.mode() == ConnectionTarget.Mode.OTHER) {
            return form.hostInput();
        }
        if (form.mode() == ConnectionTarget.Mode.LOCAL) {
            return ConnectionTarget.LOCAL_HOST;
        }
        return form.publicHost();
    }

    private void drawFieldRow(String label, String value, ConnectForm.Field rowField,
            float x, float y, float w, float h, boolean editable) {
        boolean selected = form.field() == rowField;
        batch.setColor(selected ? GameView.Palette.GLOW : GameView.Palette.WALL);
        batch.draw(whiteSprite, x - 1, y - 1, w + 2, h + 2);
        batch.setColor(GameView.Palette.BG);
        batch.draw(whiteSprite, x, y, w, h);
        font.setColor(selected ? GameView.Palette.GLOW : GameView.Palette.WALL_TOP);
        font.draw(batch, label, x + 10, y + h - 20);
        boolean showCaret = selected && editable;
        boolean empty = value == null || value.isEmpty();
        if (empty) {
            font.setColor(GameView.Palette.WALL_TOP);
        } else {
            font.setColor(selected ? GameView.Palette.WHITE : GameView.Palette.WALL_TOP);
        }
        String shown = empty ? "(vacío)" : value;
        if (showCaret) {
            shown += "_";
        }
        font.draw(batch, shown, x + 130, y + h - 20);
        if (!editable && selected) {
            font.setColor(GameView.Palette.WALL_TOP);
            String note = form.mode() == ConnectionTarget.Mode.PUBLIC
                    ? "  (de client.properties)"
                    : "  (local)";
            font.draw(batch, note, x + 130 + shown.length() * 8f, y + h - 20);
        }
    }

    /** Libera los recursos y devuelve el teclado al procesador por defecto. */
    public void dispose() {
        if (Gdx.input.getInputProcessor() == this) {
            Gdx.input.setInputProcessor(null);
        }
        if (batch != null) {
            batch.dispose();
            font.dispose();
            whiteSprite.dispose();
            batch = null;
        }
    }

    private void tryConnect() {
        String validation = form.validationError();
        if (validation != null) {
            error = validation;
            return;
        }
        error = null;
        onConnect.accept(form.toConfig(base));
    }

    // ------------------------------------------------------------------
    // InputProcessor
    // ------------------------------------------------------------------

    @Override
    public boolean keyDown(int keycode) {
        switch (keycode) {
            case Input.Keys.ESCAPE -> {
                Gdx.app.exit();
                return true;
            }
            case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> {
                tryConnect();
                return true;
            }
            case Input.Keys.UP -> {
                form.moveField(-1);
                error = null;
                return true;
            }
            case Input.Keys.DOWN, Input.Keys.TAB -> {
                form.moveField(1);
                error = null;
                return true;
            }
            case Input.Keys.LEFT -> {
                if (form.field() == ConnectForm.Field.TARGET) {
                    form.cycleMode(-1);
                } else {
                    form.moveField(-1);
                }
                error = null;
                return true;
            }
            case Input.Keys.RIGHT -> {
                if (form.field() == ConnectForm.Field.TARGET) {
                    form.cycleMode(1);
                } else {
                    form.moveField(1);
                }
                error = null;
                return true;
            }
            case Input.Keys.BACKSPACE -> {
                form.backspace();
                error = null;
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    @Override
    public boolean keyTyped(char character) {
        if (character >= 32 && character < 127) {
            form.typeChar(character);
            error = null;
            return true;
        }
        return false;
    }

    @Override
    public boolean keyUp(int keycode) {
        return false;
    }

    @Override
    public boolean touchDown(int screenX, int screenY, int pointer, int button) {
        return false;
    }

    @Override
    public boolean touchUp(int screenX, int screenY, int pointer, int button) {
        return false;
    }

    @Override
    public boolean touchDragged(int screenX, int screenY, int pointer) {
        return false;
    }

    @Override
    public boolean touchCancelled(int screenX, int screenY, int pointer, int button) {
        return false;
    }

    @Override
    public boolean mouseMoved(int screenX, int screenY) {
        return false;
    }

    @Override
    public boolean scrolled(float amountX, float amountY) {
        return false;
    }

    /** @return el formulario (los tests y la verificación miran su estado). */
    ConnectForm form() {
        return form;
    }
}
