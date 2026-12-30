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
import java.io.IOException;
import java.net.BindException;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import ve.ucab.crystalheist.net.ConnectionTarget;

/**
 * Punto de entrada de la ventana: menú Solo / Online-LAN / Alojar partida.
 *
 * <ul>
 *   <li><b>Solo</b> ({@code --mode solo} o el menú): delega entero en la
 *       vista de F1 ({@link GameView}) sin tocarla.</li>
 *   <li><b>Online / LAN</b> ({@code --mode online} o el menú): abre la
 *       conexión ({@link ConnectView}: servidor público, local u otra IP;
 *       puerto y clave) y luego {@link OnlineView}.</li>
 *   <li><b>Alojar partida</b> ({@code --mode host} o el menú): arranca el
 *       {@link EmbeddedServer} en esta PC y conecta el cliente a
 *       {@code localhost}; el lobby muestra las IP locales para que los
 *       demás entren por LAN (doc 13 §3–4).</li>
 * </ul>
 */
public final class MainView implements ApplicationListener {

    private static final Logger LOG = Logger.getLogger(MainView.class.getName());

    private static final String[] OPCIONES = {"SOLO", "ONLINE / LAN", "ALOJAR PARTIDA"};

    private static final String[][] DESCRIPCIONES = {
        {"Partida local:", "tu héroe contra la IA."},
        {"Servidor público, local", "u otra IP (3 jugadores)."},
        {"Servidor embebido en esta PC:", "los demás entran por IP."},
    };

    private final LauncherConfig config;
    private GameView soloView;
    private OnlineView onlineView;
    private ConnectView connectView;
    /** Menú de ajustes modal (F4 fase 4, A4); {@code null} si no está abierto. */
    private SettingsView settingsView;
    private EmbeddedServer hostedServer;
    /**
     * Rescriptor de descubrimiento LAN (F4 fase 4): corre junto al servidor
     * embebido cuando esta PC aloja la partida, para que otros clientes de la
     * LAN la descubran por UDP (doc 13 §4.4). {@code null} si no se aloja.
     */
    private LanResponder lanResponder;
    private SpriteBatch batch;
    private BitmapFont font;
    private Texture whiteSprite;
    /**
     * Motor de audio (F4): dura toda la ventana, lo reciben las vistas por
     * {@code setAudio} y se libera en {@link #dispose()}. {@code null} si no
     * hay dispositivo de audio (el juego sigue en silencio).
     */
    private GameAudio audio;
    /**
     * Mezcla de audio (F4): se carga de {@code audio.properties} en {@link
     * #create()} y se conserva aunque no haya dispositivo de audio ({@link
     * #audio} quedaría {@code null}), para que el menú de ajustes siempre
     * tenga una mezcla que editar y guardar.
     */
    private AudioMixer audioMixer;
    /**
     * Perfil local (F4 M8, doc 16 §M8): partidas, victorias, cristales y
     * rango. Se carga de {@code profile.json} en {@link #create()} (ceros si
     * falta o está roto) y lo recibe {@link OnlineView} por {@code
     * setProfile}; se sobrescribe al terminar cada partida.
     */
    private ProfileStore profile;
    private int menuCursor;
    private int pendingMode = -1;
    /**
     * Fotogramas de enfriamiento de la entrada del menú (F4 fase 4): justo
     * después de cerrar el menú de ajustes se ignora la entrada un par de
     * fotogramas para que la tecla de cierre (ENTER/ESC) no la lea el menú como
     * «confirmar modo» o «salir».
     */
    private int menuInputLock;
    private String menuError;

    /**
     * @param config arranque del cliente (host, puerto, nombre, modo, clave, lag)
     */
    public MainView(LauncherConfig config) {
        this.config = config;
    }

    /**
     * Carga la mezcla de audio ({@code audio.properties}; sin dispositivo de
     * audio el juego sigue en silencio) y el perfil local ({@code
     * profile.json}), y abre la pantalla inicial según el modo: partida solo,
     * host (servidor embebido), online o menú de conexión.
     */
    @Override
    public void create() {
        // Audio (F4): la mezcla se carga de audio.properties (defaults si
        // falta); sin dispositivo de audio el juego sigue en silencio. La
        // mezcla se conserva en audioMixer para el menú de ajustes (A4).
        this.audioMixer = AudioMixer.load(Path.of(AudioMixer.FILE_NAME));
        try {
            this.audio = new GameAudio(audioMixer);
        } catch (RuntimeException e) {
            Gdx.app.log(MainView.class.getName(), "audio no disponible: " + e);
            this.audio = null;
        }
        // Perfil local (F4 M8): igual que la mezcla, de profile.json (ceros
        // si falta o está roto — es editable a mano y nunca rompe el cliente).
        this.profile = ProfileStore.load(Path.of(ProfileStore.FILE_NAME));
        if (config.isSolo()) {
            this.soloView = new GameView(config);
            soloView.setAudio(audio);
            soloView.create();
        } else if (config.isHost()) {
            startHosting();
        } else if (config.isOnline()) {
            openOnline(config.connectionTarget(), config, null, List.of());
        } else {
            createMenuResources();
            if (audio != null) {
                audio.playMusic(GameAudio.MusicTrack.MENU);
            }
        }
    }

    private void createMenuResources() {
        this.batch = new SpriteBatch();
        this.font = new BitmapFont();
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixmap.setColor(Color.WHITE);
        pixmap.fill();
        this.whiteSprite = new Texture(pixmap);
        pixmap.dispose();
    }

    /** Reenvía el redimensionado a la pantalla activa (solo u online). */
    @Override
    public void resize(int width, int height) {
        if (soloView != null) {
            soloView.resize(width, height);
        } else if (onlineView != null) {
            onlineView.resize(width, height);
        }
    }

    /** Pinta la pantalla activa: solo, online, conexión, ajustes o menú. */
    @Override
    public void render() {
        if (soloView != null) {
            soloView.render();
        } else if (onlineView != null) {
            onlineView.render();
        } else if (connectView != null) {
            connectView.render();
        } else if (settingsView != null) {
            settingsView.render();
        } else {
            renderMenu();
        }
    }

    /** Sin acción: la ventana de escritorio no gestiona el ciclo de pausa. */
    @Override
    public void pause() {
    }

    /** Sin acción: la ventana de escritorio no gestiona el ciclo de reanudación. */
    @Override
    public void resume() {
    }

    /**
     * Libera la pantalla activa (los ajustes primero, para que guarden la
     * mezcla) y los recursos del menú; cierra el servidor embebido y el
     * rescriptor LAN para no dejar hilos huérfanos (doc 13 §4.2). El audio es
     * dueño de esta clase: se libera al final.
     */
    @Override
    public void dispose() {
        // F4 fase 4: si el menú de ajustes sigue abierto al salir, se cierra
        // (guarda la mezcla) antes que el resto. closeSettings no recrea los
        // recursos del menú porque batch todavía existe en este punto.
        if (settingsView != null) {
            settingsView.dispose();
            settingsView = null;
        }
        if (soloView != null) {
            soloView.dispose();
        } else if (onlineView != null) {
            // primero la sesión del cliente (Leave), después el servidor
            // embebido: sus hilos daemon no deben quedar huérfanos (doc 13 §4.2)
            onlineView.dispose();
            if (hostedServer != null) {
                hostedServer.close();
                hostedServer = null;
            }
            if (lanResponder != null) {
                lanResponder.close();
                lanResponder = null;
            }
        } else if (connectView != null) {
            connectView.dispose();
        } else if (batch != null) {
            batch.dispose();
            font.dispose();
            whiteSprite.dispose();
        }
        if (hostedServer != null) {
            hostedServer.close();
            hostedServer = null;
        }
        if (lanResponder != null) {
            lanResponder.close();
            lanResponder = null;
        }
        // el audio es dueño de esta clase: se libera al final (las vistas ya
        // soltaron su referencia)
        if (audio != null) {
            audio.dispose();
            audio = null;
        }
    }

    // ------------------------------------------------------------------
    // Menú Solo / Online-LAN / Alojar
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
                switch (modo) {
                    case 0 -> startSolo();
                    case 1 -> startConnect();
                    default -> startHosting();
                }
            }
            return;
        }

        if (menuInputLock > 0) {
            // F4 fase 4: enfriamiento justo después de cerrar el menú de
            // ajustes — se ignora la entrada para que la tecla de cierre no la
            // lea el menú como «confirmar modo» o «salir».
            menuInputLock--;
        } else {
            int cursorAnterior = menuCursor;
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
            if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_3)) {
                menuCursor = 2;
            }
            if (menuCursor != cursorAnterior && audio != null) {
                audio.playUi(SfxMap.UiCue.HOVER);
            }
            // F4 fase 4 (A4): S abre el menú de ajustes (volumen, pantalla
            // completa, controles) desde el menú principal.
            if (Gdx.input.isKeyJustPressed(Input.Keys.S)) {
                openSettings();
                return;
            }
            if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
                Gdx.app.exit();
            }
            if (Gdx.input.isKeyJustPressed(Input.Keys.ENTER)
                    || Gdx.input.isKeyJustPressed(Input.Keys.J)) {
                pendingMode = menuCursor;
                if (audio != null) {
                    audio.playUi(SfxMap.UiCue.CLICK);
                }
                return;
            }
        }

        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        batch.begin();
        font.setColor(GameView.Palette.WHITE);
        font.draw(batch, "CRYSTAL HEIST", 24, h - 36);
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "Elige un modo", 24, h - 62);
        float cardW = 220f;
        float cardH = 186f;
        float gap = 16f;
        float firstX = (w - (OPCIONES.length * cardW + (OPCIONES.length - 1) * gap)) / 2f;
        float y = 110f;
        for (int i = 0; i < OPCIONES.length; i++) {
            float x = firstX + i * (cardW + gap);
            boolean cursor = (i == menuCursor);
            batch.setColor(cursor ? GameView.Palette.GLOW : GameView.Palette.WALL);
            batch.draw(whiteSprite, x - 3, y - 3, cardW + 6, cardH + 6);
            batch.setColor(GameView.Palette.BG);
            batch.draw(whiteSprite, x, y, cardW, cardH);
            font.setColor(cursor ? GameView.Palette.GLOW : GameView.Palette.WHITE);
            font.draw(batch, OPCIONES[i], x + 14, y + cardH - 36);
            font.setColor(GameView.Palette.WALL_TOP);
            font.draw(batch, DESCRIPCIONES[i][0], x + 14, y + cardH - 70);
            font.draw(batch, DESCRIPCIONES[i][1], x + 14, y + cardH - 90);
            font.setColor(GameView.Palette.WALL_TOP);
            font.draw(batch, "tecla " + (i + 1), x + 14, y + 20);
        }
        if (menuError != null) {
            font.setColor(GameView.Palette.GUARD);
            font.draw(batch, menuError, 24, 74);
        }
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "A / D o 1 / 2 / 3: elegir    ENTER o J: confirmar    S: ajustes    ESC: salir",
                24, 46);
        font.setColor(GameView.Palette.WALL_TOP);
        font.draw(batch, "Jugador: " + config.name() + "   Servidor por defecto: "
                + config.host() + ":" + config.port()
                + (config.hasSimulatedLag() ? "   lag=" + config.lagMillis() + "ms" : ""),
                24, 24);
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

    /**
     * Traduce el error de arranque del servidor embebido a un mensaje para
     * el menú (doc 13 §4.2 regla 4: "Puerto en uso", no el texto técnico).
     *
     * @param error la excepción del bind
     * @return el mensaje visible
     */
    static String describeHostError(IOException error) {
        if (error instanceof BindException) {
            return "Puerto en uso: elige otro con --port o cierra el servidor que lo ocupa";
        }
        String detail = error.getMessage() == null ? "" : error.getMessage();
        if (detail.contains("in use") || detail.contains("Address already in use")) {
            return "Puerto en uso: elige otro con --port o cierra el servidor que lo ocupa";
        }
        return "No se pudo alojar el servidor: " + detail;
    }

    /** Elige Solo: libera el menú y delega en la vista de F1. */
    private void startSolo() {
        disposeMenu();
        this.soloView = new GameView(config);
        soloView.setAudio(audio);
        soloView.create();
    }

    /** Elige Online / LAN: libera el menú y abre la pantalla de conexión. */
    private void startConnect() {
        disposeMenu();
        this.connectView = new ConnectView(config, resolved ->
                openOnline(resolved.connectionTarget(), resolved, null, List.of()));
        connectView.create();
    }

    /**
     * Abre el menú de ajustes modal (F4 fase 4, A4) sobre el menú principal.
     * No libera los recursos del menú (conviven con los de la vista de ajustes);
     * al cerrar se restauran.
     */
    private void openSettings() {
        this.settingsView = new SettingsView(audioMixer, this::closeSettings);
        settingsView.create();
    }

    /**
     * Cierra el menú de ajustes y vuelve al menú principal. El enfriamiento
     * ({@link #menuInputLock}) evita que la tecla de cierre (ENTER/ESC) la lea
     * el menú como «confirmar modo» o «salir» en el fotograma siguiente.
     */
    private void closeSettings() {
        this.settingsView = null;
        menuInputLock = 2;
        if (batch == null) {
            createMenuResources();
        }
    }

    /**
     * Arranca el servidor embebido (Alojar partida) y conecta el cliente a
     * {@code localhost}. Si el puerto está ocupado vuelve al menú con un
     * mensaje claro.
     */
    private void startHosting() {
        String key = config.key() == null ? "" : config.key();
        EmbeddedServer server = new EmbeddedServer(config.port(), key);
        try {
            server.start();
        } catch (IOException e) {
            server.close();
            menuError = describeHostError(e);
            if (batch == null) {
                createMenuResources();
            }
            return;
        }
        int actualPort = server.port();
        LauncherConfig local = config.withConnection(ConnectionTarget.LOCAL_HOST, actualPort, key);
        this.hostedServer = server;
        // F4 fase 4 (doc 13 §4.4): junto al servidor embebido corre el
        // rescriptor de descubrimiento LAN, para que otros clientes de la LAN
        // encuentren esta partida con el "buscar LAN" del ConnectView.
        startLanResponder(config.name(), actualPort, server);
        List<String> ips = EmbeddedServer.localIpv4();
        openOnline(ConnectionTarget.local(actualPort), local, server, ips);
    }

    /**
     * Arranca el rescriptor UDP de descubrimiento LAN para la partida alojada.
     * Falla de modo silencioso: el descubrimiento es comodidad, no el único
     * camino (la ruta manual por IP siempre existe, doc 13 §4.5), así que un
     * UDP 5556 ocupado no impide alojar.
     */
    private void startLanResponder(String hostName, int tcpPort, EmbeddedServer server) {
        try {
            LanResponder responder = new LanResponder(hostName, tcpPort, server::playersConnected);
            responder.start();
            this.lanResponder = responder;
        } catch (IOException e) {
            // Sin descubrimiento automático; la conexión manual sigue funcionando.
            LOG.log(Level.WARNING, "lan-responder: no se pudo abrir el UDP "
                    + LanDiscovery.PORT + ", solo conexión manual", e);
        }
    }

    /** Abre la vista online con el destino y (si aloja) el servidor embebido. */
    private void openOnline(ConnectionTarget target, LauncherConfig onlineConfig,
            EmbeddedServer hosted, List<String> hostedIps) {
        disposeMenu();
        if (connectView != null) {
            connectView.dispose();
            connectView = null;
        }
        this.onlineView = new OnlineView(target, onlineConfig, hosted, hostedIps);
        onlineView.setAudio(audio);
        // F4 fase 4 (A4): la mezcla para el menú de ajustes local (ESC en
        // partida). MainView la carga y guarda; se pasa aunque audio sea null.
        onlineView.setAudioMixer(audioMixer);
        // F4 M8 (doc 16 §M8): el perfil local lo registra y muestra la
        // pantalla de fin (rango con nombre); lo carga MainView.
        onlineView.setProfile(profile);
        onlineView.create();
    }

    private void disposeMenu() {
        if (batch != null) {
            batch.dispose();
            font.dispose();
            whiteSprite.dispose();
            batch = null;
            font = null;
            whiteSprite = null;
        }
    }
}
