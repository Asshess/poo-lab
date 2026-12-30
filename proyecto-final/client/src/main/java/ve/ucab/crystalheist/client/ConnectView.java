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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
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
     * Estado del descubrimiento LAN (F4 fase 4, doc 13 §4.4). El scan corre en
     * un hilo daemon (no bloquea el render); {@link #lanScanGeneration}
     * invalida el resultado de un scan cancelado o reemplazado, para que un
     * hilo viejo no vuelva a abrir la lista.
     */
    private enum LanState {
        /** Formulario normal (ningún overlay). */
        IDLE,
        /** Broadcast en curso. */
        SCANNING,
        /** Hay ofertas que mostrar. */
        RESULTS,
        /** Scan terminado sin partidas. */
        EMPTY
    }

    private volatile LanState lanState = LanState.IDLE;
    private volatile List<ServerOffer> lanOffers = List.of();
    private int lanSelected;
    private final AtomicInteger lanScanGeneration = new AtomicInteger();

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

        // botones CONECTAR y BUSCAR LAN (centrados como par; F4 fase 4 añade
        // el descubrimiento UDP, doc 13 §4.4)
        float btnW = 190f;
        float btnH = 36f;
        float btnGap = 16f;
        float pairW = btnW * 2 + btnGap;
        float pairX = (w - pairW) / 2f;
        float btnY = 84f;
        drawActionButton("CONECTAR (ENTER)", ConnectForm.Field.CONNECT,
                pairX, btnY, btnW, btnH);
        drawActionButton("BUSCAR LAN", ConnectForm.Field.LAN_SCAN,
                pairX + btnW + btnGap, btnY, btnW, btnH);

        if (error != null) {
            font.setColor(GameView.Palette.GUARD);
            font.draw(batch, error, 16, 66);
        }
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "Flechas / TAB: campo     ENTER: acción     ESC: salir",
                16, 28);
        drawLanOverlay(w, h);
        batch.end();
    }

    /** Dibuja un botón del menú (CONECTAR / BUSCAR LAN) con su estado. */
    private void drawActionButton(String label, ConnectForm.Field buttonField,
            float x, float y, float w, float h) {
        boolean selected = form.field() == buttonField;
        batch.setColor(selected ? GameView.Palette.GLOW : GameView.Palette.WALL_TOP);
        batch.draw(whiteSprite, x - 2, y - 2, w + 4, h + 4);
        batch.setColor(selected ? GameView.Palette.WALL : GameView.Palette.BG);
        batch.draw(whiteSprite, x, y, w, h);
        font.setColor(selected ? GameView.Palette.GLOW : GameView.Palette.WHITE);
        font.draw(batch, label, x + 16, y + 23);
    }

    /**
     * Overlay del descubrimiento LAN (F4 fase 4): «Buscando…» mientras corre el
     * broadcast, la lista de ofertas cuando hay, o el aviso de «ninguna» si el
     * scan no encontró partidas. Se dibuja encima del formulario; la navegación
     * la maneja {@link #keyDown}.
     */
    private void drawLanOverlay(int w, int h) {
        LanState state = lanState;
        if (state == LanState.IDLE) {
            return;
        }
        float panelX = 40f;
        float panelY = 120f;
        float panelW = w - 80f;
        float panelH = 210f;
        // fondo oscuro semitransparente + marco
        batch.setColor(0f, 0f, 0f, 0.82f);
        batch.draw(whiteSprite, panelX, panelY, panelW, panelH);
        batch.setColor(GameView.Palette.GLOW);
        batch.draw(whiteSprite, panelX - 2, panelY - 2, panelW + 4, 2);
        batch.draw(whiteSprite, panelX - 2, panelY + panelH, panelW + 4, 2);
        batch.draw(whiteSprite, panelX - 2, panelY, 2, panelH);
        batch.draw(whiteSprite, panelX + panelW, panelY, 2, panelH);

        float tx = panelX + 20f;
        if (state == LanState.SCANNING) {
            font.setColor(GameView.Palette.GLOW);
            font.draw(batch, "BUSCANDO PARTIDAS EN LA LAN…", tx, panelY + panelH - 24);
            font.setColor(GameView.Palette.WALL_TOP);
            font.draw(batch, "Enviando broadcast al puerto UDP " + LanDiscovery.PORT,
                    tx, panelY + panelH - 50);
            font.draw(batch, "ESC cancela", tx, panelY + 24);
            return;
        }
        if (state == LanState.EMPTY) {
            font.setColor(GameView.Palette.GLOW);
            font.draw(batch, "NO SE ENCONTRÓ NINGUNA PARTIDA", tx, panelY + panelH - 24);
            font.setColor(GameView.Palette.WALL_TOP);
            font.draw(batch, "La red puede filtrar el broadcast (doc 13 §4.5).", tx, panelY + panelH - 52);
            font.draw(batch, "Usa la conexión manual: destino OTRO + IP y puerto.", tx, panelY + panelH - 74);
            font.draw(batch, "ENTER o ESC cierra", tx, panelY + 24);
            return;
        }
        // RESULTS: lista de ofertas
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "PARTIDAS EN LA LAN  (" + lanOffers.size() + ")", tx, panelY + panelH - 24);
        List<ServerOffer> offers = lanOffers;
        float lineY = panelY + panelH - 54;
        for (int i = 0; i < offers.size(); i++) {
            boolean sel = i == lanSelected;
            font.setColor(sel ? GameView.Palette.GLOW : GameView.Palette.WALL_TOP);
            String prefix = sel ? "▸ " : "  ";
            font.draw(batch, prefix + ConnectForm.offerLabel(offers.get(i)), tx, lineY);
            lineY -= 26f;
            if (lineY < panelY + 40f) {
                break;
            }
        }
        font.setColor(GameView.Palette.WALL_TOP);
        font.draw(batch, "↑/↓ elegir    ENTER conectar    ESC volver", tx, panelY + 24);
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
    // Descubrimiento LAN (F4 fase 4, doc 13 §4.4)
    // ------------------------------------------------------------------

    /**
     * Lanza el broadcast de descubrimiento en un hilo daemon (no bloquea el
     * render). {@link #lanScanGeneration} marca este scan como el vigente: si
     * el usuario cancela o vuelve a buscar antes de termine, el hilo viejo no
     * escribe su resultado.
     */
    private void startLanScan() {
        int generation = lanScanGeneration.incrementAndGet();
        lanOffers = List.of();
        lanSelected = 0;
        lanState = LanState.SCANNING;
        error = null;
        Thread scan = new Thread(() -> {
            List<ServerOffer> found;
            try {
                found = LanDiscovery.scan();
            } catch (IOException e) {
                found = List.of();
            }
            if (lanScanGeneration.get() == generation) {
                lanOffers = found;
                lanState = found.isEmpty() ? LanState.EMPTY : LanState.RESULTS;
            }
        }, "lan-scan");
        scan.setDaemon(true);
        scan.start();
    }

    /** Cierra el overlay LAN e invalida un scan en curso. */
    private void cancelLanScan() {
        lanScanGeneration.incrementAndGet();
        lanState = LanState.IDLE;
    }

    /**
     * Aplica la oferta seleccionada al formulario (modo OTRO + IP + puerto) y
     * cierra el overlay dejando el foco en CONECTAR, para que el siguiente ENTER
     * conecte a la partida descubierta.
     */
    private void selectLanOffer() {
        List<ServerOffer> offers = lanOffers;
        if (lanSelected >= 0 && lanSelected < offers.size()) {
            form.applyOffer(offers.get(lanSelected));
            form.selectField(ConnectForm.Field.CONNECT);
            error = null;
        }
        lanScanGeneration.incrementAndGet();
        lanState = LanState.IDLE;
    }

    // ------------------------------------------------------------------
    // InputProcessor
    // ------------------------------------------------------------------

    /**
     * Navegación por teclado del formulario: flechas y Tab mueven campos,
     * izquierda/derecha ciclan el modo (LAN/Online) en el campo de destino,
     * Enter conecta (o lanza el scan LAN), Backspace borra y Escape sale. Con
     * el overlay LAN abierto sus teclas son modales.
     *
     * @return {@code true} si la tecla la consumió esta pantalla
     */
    @Override
    public boolean keyDown(int keycode) {
        LanState state = lanState;
        if (state != LanState.IDLE) {
            // Overlay LAN abierto (scan o lista): sus teclas son modales.
            return lanKeyDown(keycode, state);
        }
        switch (keycode) {
            case Input.Keys.ESCAPE -> {
                Gdx.app.exit();
                return true;
            }
            case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> {
                if (form.field() == ConnectForm.Field.LAN_SCAN) {
                    startLanScan();
                } else {
                    tryConnect();
                }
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

    /** Teclas mientras el overlay LAN está abierto (scan en curso o lista). */
    private boolean lanKeyDown(int keycode, LanState state) {
        switch (keycode) {
            case Input.Keys.ESCAPE -> {
                cancelLanScan();
                return true;
            }
            case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> {
                if (state == LanState.RESULTS) {
                    selectLanOffer();
                } else {
                    cancelLanScan(); // EMPTY cierra; SCANNING lo ignora
                }
                return true;
            }
            case Input.Keys.UP -> {
                if (state == LanState.RESULTS && lanSelected > 0) {
                    lanSelected--;
                }
                return true;
            }
            case Input.Keys.DOWN, Input.Keys.TAB -> {
                if (state == LanState.RESULTS && lanSelected < lanOffers.size() - 1) {
                    lanSelected++;
                }
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /**
     * Teclea caracteres imprimibles (32..126) en el campo activo. Con el
     * overlay LAN abierto es modal: no se teclea en el formulario.
     *
     * @return {@code true} si el carácter lo consumió esta pantalla
     */
    @Override
    public boolean keyTyped(char character) {
        if (lanState != LanState.IDLE) {
            // Overlay LAN abierto: es modal, no se teclea en el formulario.
            return true;
        }
        if (character >= 32 && character < 127) {
            form.typeChar(character);
            error = null;
            return true;
        }
        return false;
    }

    /** No se usa: la interacción de esta pantalla es por pulsación de tecla. */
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

    /** @return el formulario (los tests y la verificación miran su estado). */
    ConnectForm form() {
        return form;
    }
}
