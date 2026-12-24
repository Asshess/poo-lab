package ve.ucab.crystalheist.client;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

/**
 * Punto de entrada de la ventana (F2 fase 3): menú Solo/Online.
 *
 * <ul>
 *   <li><b>Solo</b> ({@code --mode solo} o el menú): delega entero en la
 *       vista de F1 ({@link GameView}) sin tocarla.</li>
 *   <li><b>Online</b> ({@code --mode online} o el menú): abre la sesión de
 *       red ({@link OnlineView}: lobby, countdown, partida con
 *       interpolación y predicción).</li>
 *   <li>Por defecto ({@code --mode menu}) se muestra este menú; A/D o
 *       1/2 elige y ENTER confirma.</li>
 * </ul>
 */
public final class MainView implements ApplicationListener {

    private static final String[] OPCIONES = {"SOLO", "ONLINE"};

    private final LauncherConfig config;
    private GameView soloView;
    private OnlineView onlineView;
    private SpriteBatch batch;
    private BitmapFont font;
    private Texture whiteSprite;
    private int menuCursor;
    private int pendingMode = -1;

    /**
     * @param config arranque del cliente (host, puerto, nombre, modo, clave)
     */
    public MainView(LauncherConfig config) {
        this.config = config;
    }

    @Override
    public void create() {
        if (config.isSolo()) {
            this.soloView = new GameView(config);
            soloView.create();
        } else if (config.isOnline()) {
            this.onlineView = new OnlineView(config);
            onlineView.create();
        } else {
            // menú: recursos propios (libGDX solo desde create(), lección F0)
            this.batch = new SpriteBatch();
            this.font = new BitmapFont();
            Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
            pixmap.setColor(Color.WHITE);
            pixmap.fill();
            this.whiteSprite = new Texture(pixmap);
            pixmap.dispose();
        }
    }

    @Override
    public void resize(int width, int height) {
        if (soloView != null) {
            soloView.resize(width, height);
        } else if (onlineView != null) {
            onlineView.resize(width, height);
        }
    }

    @Override
    public void render() {
        if (soloView != null) {
            soloView.render();
        } else if (onlineView != null) {
            onlineView.render();
        } else {
            renderMenu();
        }
    }

    @Override
    public void pause() {
    }

    @Override
    public void resume() {
    }

    @Override
    public void dispose() {
        if (soloView != null) {
            soloView.dispose();
        } else if (onlineView != null) {
            onlineView.dispose();
        } else {
            batch.dispose();
            font.dispose();
            whiteSprite.dispose();
        }
    }

    // ------------------------------------------------------------------
    // Menú Solo/Online
    // ------------------------------------------------------------------

    private void renderMenu() {
        Gdx.gl.glClearColor(GameView.Palette.BG.r, GameView.Palette.BG.g, GameView.Palette.BG.b, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        // el modo elegido con J/ENTER se aplica cuando se suelta la tecla:
        // si se abriera la vista en el mismo frame, GameView (que confirma
        // la clase con isKeyPressed) vería la misma pulsación y saltaría la
        // selección de clase eligiendo la primera
        boolean confirmPulsada = Gdx.input.isKeyPressed(Input.Keys.J)
                || Gdx.input.isKeyPressed(Input.Keys.ENTER);
        if (pendingMode >= 0) {
            if (!debeEsperarConfirmacion(true, confirmPulsada)) {
                int modo = pendingMode;
                pendingMode = -1;
                if (modo == 0) {
                    startSolo();
                } else {
                    startOnline();
                }
            }
            return;
        }

        if (Gdx.input.isKeyJustPressed(Input.Keys.A) || Gdx.input.isKeyJustPressed(Input.Keys.LEFT)
                || Gdx.input.isKeyJustPressed(Input.Keys.D) || Gdx.input.isKeyJustPressed(Input.Keys.RIGHT)
                || Gdx.input.isKeyJustPressed(Input.Keys.TAB)) {
            menuCursor = (menuCursor + 1) % OPCIONES.length;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_1)) {
            menuCursor = 0;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_2)) {
            menuCursor = 1;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            Gdx.app.exit();
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.ENTER)
                || Gdx.input.isKeyJustPressed(Input.Keys.J)) {
            pendingMode = menuCursor;
            return;
        }

        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        batch.begin();
        font.setColor(GameView.Palette.WHITE);
        font.draw(batch, "CRYSTAL HEIST", 0, h - 320);
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "Elige un modo", 0, h - 292);
        float cardW = 300f;
        float cardH = 150f;
        float gap = 40f;
        float firstX = (w - 2 * cardW - gap) / 2f;
        float y = 60f;
        for (int i = 0; i < OPCIONES.length; i++) {
            float x = firstX + i * (cardW + gap);
            boolean cursor = (i == menuCursor);
            batch.setColor(cursor ? GameView.Palette.GLOW : GameView.Palette.WALL);
            batch.draw(whiteSprite, x - 3, y - 3, cardW + 6, cardH + 6);
            batch.setColor(GameView.Palette.BG);
            batch.draw(whiteSprite, x, y, cardW, cardH);
            font.setColor(cursor ? GameView.Palette.GLOW : GameView.Palette.WHITE);
            font.draw(batch, OPCIONES[i], x + 16, y + cardH - 40);
            font.setColor(GameView.Palette.WALL_TOP);
            font.draw(batch, i == 0
                    ? "Partida local, tu héroe contra la simulación (F1)."
                    : "Conectar a un servidor: lobby, 3 jugadores, red.", x + 16, y + cardH - 66);
        }
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "A / D o 1 / 2: elegir    ENTER o J: confirmar    ESC: salir", 0, 28);
        font.setColor(GameView.Palette.WALL_TOP);
        font.draw(batch, "Online: " + config.host() + ":" + config.port() + " como " + config.name(),
                0, 12);
        batch.end();
    }

    /**
     * Indica si hay que esperar un fotograma más antes de abrir la vista
     * elegida: mientras la tecla de confirmación siga pulsada, la vista
     * destino leería la misma pulsación (regresión verificado en vivo: al
     * elegir SOLO con J, GameView confirmaba de inmediato la clase por
     * defecto y saltaba la selección).
     *
     * @param hayModoPendiente true si ya se eligió un modo y falta abrirlo
     * @param confirmPulsada   true si J o ENTER siguen pulsados
     * @return true si todavía hay que esperar a que se suelte la tecla
     */
    static boolean debeEsperarConfirmacion(boolean hayModoPendiente, boolean confirmPulsada) {
        return hayModoPendiente && confirmPulsada;
    }

    /** Elige Solo: libera el menú y delega en la vista de F1. */
    private void startSolo() {
        disposeMenu();
        this.soloView = new GameView(config);
        soloView.create();
    }

    /** Elige Online: libera el menú y abre la sesión de red. */
    private void startOnline() {
        disposeMenu();
        this.onlineView = new OnlineView(config);
        onlineView.create();
    }

    private void disposeMenu() {
        batch.dispose();
        font.dispose();
        whiteSprite.dispose();
        batch = null;
        font = null;
        whiteSprite = null;
    }
}
