package ve.ucab.crystalheist.client;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import ve.ucab.crystalheist.guard.GuardStateType;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.map.ArtificialWall;
import ve.ucab.crystalheist.map.DestructibleBlock;
import ve.ucab.crystalheist.map.ExplosiveBarrel;
import ve.ucab.crystalheist.map.FloorTile;
import ve.ucab.crystalheist.map.IndestructibleWall;
import ve.ucab.crystalheist.map.Tile;
import ve.ucab.crystalheist.model.Direction;
import ve.ucab.crystalheist.net.AbilityIntent;
import ve.ucab.crystalheist.net.ChooseClass;
import ve.ucab.crystalheist.net.ConfigureMatch;
import ve.ucab.crystalheist.net.ConnectionTarget;
import ve.ucab.crystalheist.net.DashIntent;
import ve.ucab.crystalheist.net.EventKind;
import ve.ucab.crystalheist.net.GameEventMsg;
import ve.ucab.crystalheist.net.GameMode;
import ve.ucab.crystalheist.net.HeroState;
import ve.ucab.crystalheist.net.MapStyle;
import ve.ucab.crystalheist.net.MatchEnd;
import ve.ucab.crystalheist.net.MatchStart;
import ve.ucab.crystalheist.net.MoveIntent;
import ve.ucab.crystalheist.net.ReadyToggle;
import ve.ucab.crystalheist.net.RoomUpdate;
import ve.ucab.crystalheist.net.RoomVisibility;
import ve.ucab.crystalheist.net.SetMatchOptions;
import ve.ucab.crystalheist.net.ShootIntent;
import ve.ucab.crystalheist.net.Snapshot;
import ve.ucab.crystalheist.rules.AwardTitle;
import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.GameConfig;
import ve.ucab.crystalheist.rules.MatchRules;
import ve.ucab.crystalheist.rules.Mutator;

/**
 * Modo online (F2 fase 3): conexión, lobby, countdown y partida.
 *
 * <p>La partida combina las dos técnicas de plan 04 §5: los héroes
 * <b>remotos</b> se dibujan interpolados desde el
 * {@link SnapshotBuffer} (buffer de 100 ms, configurable) y el héroe
 * <b>local</b> usa {@link HeroPrediction} (predicción + reconciliación
 * con el snapshot más reciente). El cliente solo envía intenciones
 * (regla 1 de {@code AGENTS.md}): {@link MoveIntent} de nivel
 * (bitmask), {@link ShootIntent} y {@link AbilityIntent}; el daño, la
 * posición real y la victoria las decide el servidor.</p>
 *
 * <p>Pantallas según {@link NetSession.State}: CONNECTING (overlay),
 * ROOM_MENU (selección de sala, F3 fase 7), LOBBY (tarjetas por jugador,
 * elección de clase, listo, host configura mapa/modo, código de sala grande),
 * COUNTDOWN (dim + aviso), MATCH (partida), GAME_OVER (ganador + revancha) y
 * DISCONNECTED (mensaje + reintento). Paleta A · Cryo, igual que {@link
 * GameView}.</p>
 */
public final class OnlineView {

    private static final HeroClass[] CLASES = HeroClass.values();
    private static final MapStyle[] ESTILOS = MapStyle.values();
    private static final GameMode[] MODOS = GameMode.values();
    /** Mutadores elegibles en el lobby (F4 fase 5, V6; doc 16 §M3). */
    private static final Mutator[] MUTADORES = Mutator.values();
    /**
     * Etiquetas del panel de interruptores (F4 fase 5, doc 16 §2 y §4): el
     * índice de cada etiqueta es el bit de {@link Features#mask()} — el
     * orden M1-M9 del doc es el orden de los flags.
     */
    private static final String[] SWITCHES_DEV = {
            "M1 Ruido", "M2 Sobrecarga", "M3 Mutadores", "M4 Líder marcado",
            "M5 Cristal mayor", "M6 Barriles", "M7 Guardias variedad",
            "M8 Premios", "M9 Esquiva"};

    /** Retardo de dibujo de la interpolación (plan 04 §5: 100 ms). */
    private static final long DRAW_DELAY_MILLIS = SnapshotBuffer.DEFAULT_DRAW_DELAY_MILLIS;

    private final ConnectionTarget target;
    private final LauncherConfig config;
    private final EmbeddedServer hosted;
    private final List<String> hostedIps;
    private final CameraController camera = new CameraController();
    private final Map<Integer, String> nombresPorId = new HashMap<>();

    private NetSession session;
    private SpriteBatch batch;
    private BitmapFont font;
    /** Fuente grande del código de sala en el lobby (F3 fase 7, ~2.3×). */
    private BitmapFont codeFont;
    /** Fuente grande del número de la cuenta final dramática (S7, F4 fase 2). */
    private BitmapFont bigFont;
    private Texture whiteSprite;
    /**
     * Renderizador de figuras para la flecha de borde a la Zona de Escape
     * (A3, F4 fase 3): triángulo con vértices calculados (sin ambigüedad de
     * rotación de {@link SpriteBatch}). Pase separado tras {@code batch.end()}.
     */
    private ShapeRenderer shape;
    /** Epoch (ns) del pulso seno del resplandor del Núcleo (A1, F4 fase 3). */
    private final long renderEpochNano = System.nanoTime();
    /** Menú de salas (F3 fase 7); se crea al entrar en ROOM_MENU y se destruye al salir. */
    private RoomMenuView roomMenu;
    /** Motor de audio dueño de {@link MainView} (F4); {@code null} = sin audio. */
    private GameAudio audio;
    /**
     * Mezcla de audio (F4 fase 4, A4): la misma instancia que {@link MainView}
     * carga y guarda. El menú de ajustes local (ESC en partida) la edita; se
     * inyecta con {@link #setAudioMixer} porque {@link #audio} puede ser
     * {@code null} (sin dispositivo de audio) y los ajustes deben funcionar
     * igual (persisten aunque no suene nada).
     */
    private AudioMixer audioMixer;
    /**
     * Perfil local (F4 M8, doc 16 §M8): partidas, victorias, cristales y
     * rango con nombre. Lo carga y pasa {@link MainView} (mismo patrón que
     * la mezcla de audio); {@code null} = sin perfil (los tests): la
     * pantalla de fin omite el rango y no se registra nada.
     */
    private ProfileStore profile;
    /**
     * Guard de identidad del registro de perfil (F4 M8): el {@code
     * MatchEnd} ya registrado. {@link #renderGameOver} se llama cada
     * fotograma; solo se registra cuando llega un {@code MatchEnd} nuevo
     * (identidad, no {@code equals}: dos partidas pueden empatar stats).
     */
    private MatchEnd profiledEnd;
    /**
     * Caja de jugos de la partida (F4 fase 2): destello, sacudida,
     * partículas, números flotantes, barra con retraso, viñeta y rebotes.
     * Solo display; se crea en {@link #iniciarPartida} con semilla de reloj.
     */
    private MatchEffects effects;
    /**
     * Último estado del que ya sonó la música/sting (F4): los cortes se
     * disparan una sola vez por transición, no cada fotograma.
     */
    private NetSession.State lastAudioState;
    /** Último segundo pintado de la cuenta final (tic-tac de F4, solo display). */
    private int lastCountdownSeg = -1;
    /**
     * Olas de ruido (F4 M1, doc 16 §M1): registro puro de los
     * {@code NOISE_EMITTED} que van llegando; se dibujan como círculos
     * concéntricos tenues que se expanden y apagan. Se limpia en cada
     * {@link #iniciarPartida} (revancha nueva, olas de la partida anterior).
     */
    private final NoiseWaves noiseWaves = new NoiseWaves();
    /**
     * Epoch (ms) del aviso de sobrecarga del Núcleo (F4 M2, doc 16 §M2):
     * arranca con el {@code SURGE_WARNING} y se limpia con el
     * {@code SURGE_FIRED} (o con la revancha). Solo display: el reloj del
     * banner es el local, igual que la muerte súbita. {@code -1} = sin aviso.
     */
    private long surgeWarningMillis = -1;
    /**
     * Id del héroe marcado como líder (F4 M4, doc 16 §M4), o {@code -1} si
     * nadie lo está. Lo anclan los eventos {@code LEADER_MARKED} /
     * {@code LEADER_CLEARED} del servidor (la decisión es suya: total ≥
     * {@code GameConfig.LEADER_MARK_TOTAL}). Solo display: flecha pulsante de
     * borde hacia él y objetivo «Marcado» sobre su cabeza. Se limpia en
     * {@link #iniciarPartida} y {@link #resetMatch} (revancha).
     */
    private int leaderId = -1;

    // lobby
    private int classCursor = 0;
    private int styleCursor = 0;
    private int modeCursor = 0;
    /** Mutador elegido (F4 fase 5): se ancla al {@code RoomUpdate} del servidor. */
    private int mutatorCursor = 0;
    /** Panel de interruptores --dev abierto (F4 fase 5): solo anfitrión + servidor --dev. */
    private boolean devPanelOpen;
    /** Interruptor seleccionado del panel --dev (índice 0-8 = bits M1-M9). */
    private int devSwitchCursor;

    // partida
    private CollisionGrid grid;
    private MatchStart matchStart;
    /**
     * Reglas de balance derivadas del mutador del {@code MatchStart} (F4
     * fase 5, V6): la niebla y el cono de visión de display las leen en vez
     * de {@link GameConfig} fijo (el servidor manda; aquí es solo display).
     * Con {@link Mutator#NONE} equivale a {@code GameConfig}.
     */
    private MatchRules matchRules = MatchRules.of(Mutator.NONE);
    private HeroPrediction prediction;
    private int lastSentMask = -1;
    private int sequence = 0;
    private Direction facing = Direction.EAST;
    private final Set<Integer> seenProjectiles = new HashSet<>();
    private boolean shootSfxArmed;
    private boolean paused;
    /**
     * Menú de ajustes local abierto con ENTER desde la pausa (F4 fase 4, A4).
     * Modal sobre la partida: el servidor manda ({@link NetSession} sigue
     * recibiendo en su hilo), así que no se pausa nada — solo se deja de
     * dibujar y leer el match mientras el menú está abierto. {@code null} si
     * no está abierto.
     */
    private SettingsView matchSettings;
    /**
     * Fotogramas de enfriamiento de la entrada del match tras cerrar el menú
     * de ajustes: evita que la tecla de cierre la lea {@link #updateMatch}
     * como «conmutar pausa» o «mover/disparar».
     */
    private int matchInputLock;
    /**
     * Banner de la cuenta regresiva final (F3 fase 5, RF-22): id del líder
     * y instante local de llegada del {@code COUNTDOWN_STARTED}. El
     * restante se calcula con el reloj local
     * ({@link GameConfig#FINAL_COUNTDOWN_SECONDS} − transcurrido): es solo
     * display, la cuenta la lleva el servidor y el {@code MatchEnd} llega
     * cuando de verdad termina. {@code -1} = sin cuenta activa.
     */
    private int countdownLeaderId = -1;
    private long countdownStartMillis = -1;
    /**
     * Banner de muerte súbita (F3 fase 6; ambig. 3 de {@code 01} §3):
     * instante local de llegada del {@code SUDDEN_DEATH}. El restante se
     * calcula con el reloj local ({@link GameConfig#SUDDEN_DEATH_SECONDS} −
     * transcurrido): solo display, la prórroga la lleva el servidor y el
     * {@code MatchEnd} llega cuando de verdad termina. {@code -1} = sin
     * súbita activa. Nunca se solapa con el banner de la cuenta final: la
     * súbita solo arranca sin cuenta activa ({@code ExtractionVictory}).
     */
    private long suddenDeathStartMillis = -1;
    /**
     * Instante local del último {@code AbilityIntent} enviado (F3 fase 6):
     * la barra de cooldown del HUD online es una estimación display-only
     * desde esta pulsación (el servidor manda y rechaza lo que no toca;
     * mismo patrón que el reloj local del banner de cuenta final).
     * {@code -1} = nunca se pulsó (barra llena, «K listo»).
     */
    private long abilitySentMillis = -1;

    /**
     * Vista online con el destino deducido de la configuración (arranque
     * directo {@code --mode online}).
     *
     * @param config arranque del cliente (host, puerto, nombre, clave, lag)
     */
    public OnlineView(LauncherConfig config) {
        this(config.connectionTarget(), config, null, List.of());
    }

    /**
     * Vista online con el destino elegido en el menú (o alojado en esta PC).
     *
     * @param target destino de conexión (modo, host, puerto)
     * @param config arranque del cliente (nombre, clave, lag)
     * @param hosted servidor embebido si esta ventana aloja la partida
     * @param hostedIps direcciones IPv4 locales para dictar a los demás
     */
    public OnlineView(ConnectionTarget target, LauncherConfig config, EmbeddedServer hosted,
            List<String> hostedIps) {
        this.target = target;
        this.config = config;
        this.hosted = hosted;
        this.hostedIps = List.copyOf(hostedIps);
    }

    /** Crea los recursos GL y abre la sesión de red (el hilo lector arranca solo). */
    public void create() {
        this.batch = new SpriteBatch();
        this.font = new BitmapFont();
        // Código de sala grande en el lobby (F3 fase 7): segunda instancia
        // escalada para no afectar al texto normal.
        this.codeFont = new BitmapFont();
        this.codeFont.getData().setScale(2.3f);
        // Número grande de la cuenta final dramática (S7, F4 fase 2).
        this.bigFont = new BitmapFont();
        this.bigFont.getData().setScale(2.6f);
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixmap.setColor(Color.WHITE);
        pixmap.fill();
        this.whiteSprite = new Texture(pixmap);
        pixmap.dispose();
        this.shape = new ShapeRenderer();
        this.session = NetSession.connect(target, config.name(), config.key(),
                config.lagMillis());
    }

    /** Engancha el motor de audio dueño de {@link MainView} (F4). */
    public void setAudio(GameAudio audio) {
        this.audio = audio;
    }

    /**
     * Inyecta la mezcla de audio para el menú de ajustes local (F4 fase 4,
     * A4). {@link MainView} la pasa porque es quien la carga y guarda; así los
     * ajustes funcionan aunque {@link #audio} sea {@code null}.
     *
     * @param audioMixer mezcla viva del cliente (no null)
     */
    public void setAudioMixer(AudioMixer audioMixer) {
        this.audioMixer = audioMixer;
    }

    /**
     * Inyecta el perfil local (F4 M8, doc 16 §M8). {@link MainView} lo pasa
     * porque es quien lo carga de {@code profile.json} y lo guarda; sin él
     * la pantalla de fin no pinta rango y no se registra nada.
     *
     * @param profile perfil vivo del cliente (o {@code null})
     */
    public void setProfile(ProfileStore profile) {
        this.profile = profile;
    }

    /** La ventana no es redimensionable (768×448); no hay que hacer nada. */
    public void resize(int width, int height) {
    }

    /**
     * Un frame del modo online: limpia el fondo, actualiza música y sting por
     * estado, destruye el menú de salas y el de ajustes si el estado de la
     * sesión cambió (para no dejar un InputProcessor sobre otra pantalla) y
     * pinta la pantalla correspondiente al estado ({@code CONNECTING},
     * {@code ROOM_MENU}, {@code LOBBY}, {@code COUNTDOWN}, {@code MATCH},
     * {@code GAME_OVER}, {@code DISCONNECTED}).
     */
    public void render() {
        float dt = Gdx.graphics.getDeltaTime();
        Gdx.gl.glClearColor(GameView.Palette.BG.r, GameView.Palette.BG.g, GameView.Palette.BG.b, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        // Música/sting por estado (F4): una sola vez por transición.
        updateAudioState();
        // F3 fase 7: el menú de salas es un InputProcessor; al salir de
        // ROOM_MENU se destruye (devuelve el teclado) antes de que ninguna
        // otra pantalla sondee teclas.
        if (session.state() != NetSession.State.ROOM_MENU && roomMenu != null) {
            roomMenu.dispose();
            roomMenu = null;
        }
        // F4 fase 4: el menú de ajustes solo vive en la partida; si el estado
        // cambia (fin de partida, desconexión) con él abierto, se cierra para
        // no dejarlo de InputProcessor sobre otra pantalla.
        if (session.state() != NetSession.State.MATCH && matchSettings != null) {
            matchSettings.dispose();
            matchSettings = null;
        }
        switch (session.state()) {
            case CONNECTING -> renderConnecting();
            case ROOM_MENU -> renderRoomMenu();
            case LOBBY -> renderLobby();
            case COUNTDOWN -> renderCountdown();
            case MATCH -> renderMatch(dt);
            case GAME_OVER -> renderGameOver();
            case DISCONNECTED -> renderDisconnected();
        }
    }

    /**
     * Menú de salas (F3 fase 7): lo gestiona {@link RoomMenuView} (crea sus
     * recursos GL y toma el teclado la primera vez; se destruye al salir del
     * estado). Lo llama {@link #render()} cuando la sesión está en
     * {@code ROOM_MENU}.
     */
    private void renderRoomMenu() {
        if (roomMenu == null) {
            roomMenu = new RoomMenuView(session, config.name());
            roomMenu.create();
        }
        roomMenu.render();
    }

    /** Cierra la sesión (envía {@code Leave}) y libera los recursos GL. */
    public void dispose() {
        if (session != null) {
            session.close();
        }
        if (roomMenu != null) {
            roomMenu.dispose();
            roomMenu = null;
        }
        // F4 fase 4: si el menú de ajustes sigue abierto al salir, se cierra
        // (guarda la mezcla). closeMatchSettings no toca recursos GL.
        if (matchSettings != null) {
            matchSettings.dispose();
            matchSettings = null;
        }
        batch.dispose();
        font.dispose();
        codeFont.dispose();
        bigFont.dispose();
        whiteSprite.dispose();
        shape.dispose();
        // el audio es dueño MainView: se libera allí, no aquí
    }

    // ------------------------------------------------------------------
    // Pantallas
    // ------------------------------------------------------------------

    private void renderConnecting() {
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            Gdx.app.exit();
        }
        int w = Gdx.graphics.getWidth();
        batch.begin();
        font.setColor(GameView.Palette.WHITE);
        font.draw(batch, "CRYSTAL HEIST", 0, Gdx.graphics.getHeight() - 320);
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "Conectando a " + target.host() + ":" + target.port() + "...",
                w / 2f - 110, Gdx.graphics.getHeight() / 2f);
        font.setColor(GameView.Palette.WALL_TOP);
        font.draw(batch, "como " + config.name(), w / 2f - 50, Gdx.graphics.getHeight() / 2f - 22);
        if (hosted != null) {
            font.setColor(GameView.Palette.GLOW);
            font.draw(batch, "Alojando en esta PC · puerto " + hosted.port(),
                    w / 2f - 100, Gdx.graphics.getHeight() / 2f - 48);
            font.setColor(GameView.Palette.WALL_TOP);
            int line = 0;
            for (String ip : hostedIps) {
                font.draw(batch, ip, w / 2f - 100,
                        Gdx.graphics.getHeight() / 2f - 68 - line * 16);
                line++;
                if (line >= 3) {
                    break;
                }
            }
        } else if (config.hasSimulatedLag()) {
            font.draw(batch, "Latencia simulada: " + config.lagMillis() + " ms",
                    w / 2f - 80, Gdx.graphics.getHeight() / 2f - 48);
        }
        font.draw(batch, "ESC: salir", w / 2f - 30, 30);
        batch.end();
    }

    private void renderLobby() {
        RoomUpdate room = session.latestRoomUpdate();
        RoomUpdate.RoomPlayer me = meEn(room);
        sincronizarCursos(room, me);
        procesarInputLobby(room, me);

        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        batch.begin();
        font.setColor(GameView.Palette.WHITE);
        font.draw(batch, "CRYSTAL HEIST", 0, h - 26);
        font.setColor(GameView.Palette.GLOW);
        String code = session.roomCode();
        font.draw(batch, code.isEmpty() ? "Entrando en la sala..." : "SALA " + code, 8, h - 50);
        if (room != null) {
            font.setColor(GameView.Palette.WALL_TOP);
            String hostHint = (me != null && me.isHost())
                    ? room.features().mutators()
                            ? "   (M: mapa, N: modo, V: mutador)"
                            : "   (M: mapa, N: modo)"
                    : "   (los define el anfitrión)";
            font.draw(batch, "Mapa: " + room.mapStyle() + "   Modo: " + room.mode() + hostHint,
                    8, h - 70);
            // Mutador (F4 fase 5, V6, doc 16 §M3): estado real del servidor;
            // con M3 apagado la sala normaliza a NONE y se muestra así.
            font.setColor(GameView.Palette.CRYSTAL);
            String mutHint = (me != null && me.isHost() && room.features().mutators())
                    ? "   (V: cambiar)" : "";
            font.draw(batch, "Mutador: " + room.mutator() + mutHint, 8, h - 90);
            font.setColor(GameView.Palette.WALL_TOP);
            font.draw(batch, "Semilla: " + room.seed(), 8, h - 110);
            if (hosted != null) {
                drawHostingInfo(h);
            }
        }
        // Código de sala ENORME (F3 fase 7): esquina superior derecha (espacio
        // libre: la columna izquierda y las tarjetas no llegan ahí) para que el
        // anfitrión lo dicta a los demás, con el chip de visibilidad debajo.
        // El color se pone en codeFont (no en font): son instancias distintas
        // y font.setColor no afecta a codeFont — con el bug, el código salía
        // en blanco. Espaciado en coords de ventana: SALA 20..31, código
        // 48..83 (glifos a 2.3×), chip 92..103; las tarjetas empiezan en 177.
        if (!code.isEmpty()) {
            font.setColor(GameView.Palette.WALL_TOP);
            font.draw(batch, "SALA", w - 150, h - 20);
            codeFont.setColor(GameView.Palette.GLOW);
            codeFont.draw(batch, code, w - 150, h - 48);
            if (room != null) {
                font.setColor(room.visibility() == RoomVisibility.PUBLIC
                        ? GameView.Palette.CRYSTAL : GameView.Palette.TRAP);
                font.draw(batch, RoomMenuForm.visibilityLabel(room.visibility()),
                        w - 150, h - 92);
            }
        }
        // tarjetas: una por puesto (slot 0..2)
        float cardW = 220f;
        float cardH = 190f;
        float gap = 20f;
        float totalW = 3 * cardW + 2 * gap;
        float firstX = (w - totalW) / 2f;
        float firstY = 78f;
        for (int slot = 0; slot < 3; slot++) {
            RoomUpdate.RoomPlayer p = room == null ? null : porSlot(room, slot);
            float x = firstX + slot * (cardW + gap);
            float y = firstY;
            boolean soyYo = p != null && p.id() == session.localId();
            batch.setColor(soyYo ? GameView.Palette.GLOW : GameView.Palette.WALL);
            batch.draw(whiteSprite, x - 3, y - 3, cardW + 6, cardH + 6);
            batch.setColor(GameView.Palette.BG);
            batch.draw(whiteSprite, x, y, cardW, cardH);
            font.setColor(soyYo ? GameView.Palette.GLOW : GameView.Palette.WALL_TOP);
            font.draw(batch, "Puesto " + (slot + 1), x + 12, y + cardH - 26);
            font.setColor(GameView.Palette.WHITE);
            font.draw(batch, p == null ? "-" : p.name() + (p.isHost() ? "  (anfitrión)" : ""),
                    x + 12, y + cardH - 50);
            if (p != null) {
                font.setColor(p.heroClass() == null ? GameView.Palette.WALL_TOP
                        : claseColor(p.heroClass()));
                font.draw(batch, p.heroClass() == null ? "sin clase" : nombreClase(p.heroClass()),
                        x + 12, y + cardH - 72);
                font.setColor(p.ready() ? GameView.Palette.GLOW : GameView.Palette.WALL_TOP);
                font.draw(batch, p.ready() ? "LISTO" : "listo (R)", x + 12, y + cardH - 94);
            }
        }
        // Panel de interruptores --dev (F4 fase 5, doc 16 §2): solo cuando
        // el anfitrión lo abrió y el servidor arrancó con --dev.
        if (devPanelOpen && me != null && me.isHost() && session.devMode() && room != null) {
            dibujarPanelDev(room);
        }
        // F4 fase 4 (07 §6): los controles del juego visibles en el lobby, en
        // una línea compacta y sutil (la lista completa está en Ajustes).
        font.setColor(GameView.Palette.WALL_TOP);
        font.draw(batch, ControlsHelp.oneLiner(), 8, 52);
        font.setColor(GameView.Palette.GLOW);
        String ayuda = "A / D: clase   J o ENTER: elegir   R: listo";
        if (me != null && me.isHost()) {
            ayuda += "   V: mutador";
            if (session.devMode()) {
                ayuda += "   P: panel dev";
            }
        }
        ayuda += "   ESC: salir";
        font.draw(batch, ayuda, 8, 30);
        batch.end();
    }

    /**
     * Panel de interruptores M1-M9 (F4 fase 5, doc 16 §2): solo el
     * anfitrión y solo con el servidor en {@code --dev}. A/D mueve el
     * selector, W/S/J/ENTER alterna el bit; el {@code RoomUpdate}
     * siguiente refleja el estado real que decidió el servidor.
     */
    private void dibujarPanelDev(RoomUpdate room) {
        float panelW = 380f;
        float panelH = 240f;
        float x = (Gdx.graphics.getWidth() - panelW) / 2f;
        float y = 62f;
        batch.setColor(0f, 0f, 0f, 0.85f);
        batch.draw(whiteSprite, x - 4, y - 4, panelW + 8, panelH + 8);
        batch.setColor(GameView.Palette.BG);
        batch.draw(whiteSprite, x, y, panelW, panelH);
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "PANEL DEV (servidor --dev)", x + 12, y + panelH - 18);
        font.setColor(GameView.Palette.WHITE);
        for (int i = 0; i < SWITCHES_DEV.length; i++) {
            boolean encendido = (room.features().mask() & (1 << i)) != 0;
            boolean cursor = i == devSwitchCursor;
            font.setColor(cursor ? GameView.Palette.GLOW : GameView.Palette.WHITE);
            font.draw(batch, (cursor ? "> " : "   ") + SWITCHES_DEV[i]
                    + (encendido ? "   [ON]" : "   [off]"), x + 12, y + panelH - 42 - i * 18);
        }
        font.setColor(GameView.Palette.WALL_TOP);
        font.draw(batch, "A / D: elegir   W S J ENTER: alternar   P: cerrar", x + 12, y + 14);
    }

    /**
     * Panel de "Alojar partida" en el lobby (doc 13 §4.2–4.3): puerto,
     * jugadores conectados y TODAS las IPv4 locales con el nombre del
     * adaptador, para que el anfitrión dicte la de su WiFi.
     */
    private void drawHostingInfo(int h) {
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "Aloja LAN · puerto " + hosted.port() + " · "
                + hosted.playersConnected() + "/3 jugadores", 8, h - 130);
        font.setColor(GameView.Palette.WALL_TOP);
        int line = 0;
        for (String ip : hostedIps) {
            if (line >= 3) {
                break;
            }
            font.draw(batch, "IP local: " + ip, 8, h - 148 - line * 18);
            line++;
        }
        if (hostedIps.isEmpty()) {
            font.draw(batch, "IP local: (sin red detectada; usa localhost)", 8, h - 148);
        } else if (hostedIps.size() > 3) {
            font.draw(batch, "... y " + (hostedIps.size() - 3) + " interfaz(es) más",
                    8, h - 148 - line * 18);
        }
    }

    private void renderCountdown() {
        batch.begin();
        batch.setColor(0f, 0f, 0f, 0.6f);
        batch.draw(whiteSprite, 0f, 0f, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        font.setColor(GameView.Palette.WHITE);
        font.draw(batch, "CRYSTAL HEIST", 0, h - 26);
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "¡Comenzando!", w / 2f - 60, h / 2f);
        font.setColor(GameView.Palette.WALL_TOP);
        RoomUpdate room = session.latestRoomUpdate();
        String seedText = room == null ? "" : "   Semilla: " + room.seed();
        font.draw(batch, "SALA " + session.roomCode() + seedText, 8, h - 50);
        batch.end();
    }

    private void renderDisconnected() {
        batch.begin();
        int h = Gdx.graphics.getHeight();
        font.setColor(GameView.Palette.WHITE);
        font.draw(batch, "DECONEXION", 0, h - 320);
        font.setColor(GameView.Palette.GUARD);
        String msg = session.errorMessage();
        font.draw(batch, msg == null ? "Desconectado" : msg, 8, h - 60);
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "R: reintentar    ESC: salir", 8, 30);
        batch.end();
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            Gdx.app.exit();
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.R)) {
            reconnect();
        }
    }

    /**
     * Pantalla de ganador (F3 fase 5, RF-21): quién ganó (o empate) con las
     * stats por jugador —bajas y cristales depositados— y la semilla del
     * mapa. <b>Revancha</b> (F3 fase 7): R/ENTER/SPACE pide revancha
     * ({@link NetSession#requestRematch()}) y descarta la pantalla
     * ({@link NetSession#dismissGameOver()}) para volver al lobby ya listo —
     * el servidor arranca la cuenta cuando los tres la piden—; <b>ESC</b>
     * sale de la sala ({@link NetSession#leaveRoom()}) y vuelve al menú de
     * salas. El servidor ya reabrió la sala (el {@code RoomUpdate(OPEN)} no
     * pisa este estado).
     */
    private void renderGameOver() {
        MatchEnd end = session.matchEnd();
        // F4 M8 (doc 16 §M8): el perfil local se registra una sola vez por
        // MatchEnd (guard de identidad: esto se llama cada fotograma).
        if (end != null && end != profiledEnd) {
            profiledEnd = end;
            registrarPerfil(end);
        }
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        batch.begin();
        batch.setColor(0f, 0f, 0f, 0.75f);
        batch.draw(whiteSprite, 0f, 0f, w, h);
        font.setColor(GameView.Palette.GLOW);
        String titulo = end == null || end.winnerId() == MatchEnd.NO_WINNER
                ? "¡EMPATE!"
                : "¡GANÓ " + nombreDe(end.winnerId()) + "!";
        font.draw(batch, titulo, w / 2f - titulo.length() * 5f, h - 60);
        int y = h - 110;
        if (end != null) {
            // S10 (F4 fase 5, doc 07 §2): stats ampliadas del contrato V6 —
            // además de bajas y cristales, muertes, bloques rotos y daño a
            // rivales. F4 M8 (doc 16 §M8): columna de título ganada (el
            // AWARDS_COMPUTED que el servidor difundió antes del MatchEnd).
            font.setColor(GameView.Palette.WHITE);
            font.draw(batch, String.format("%-16s  %-16s  %4s   %6s   %6s   %6s   %5s",
                    "Jugador", "Título", "Bajas", "Cristales", "Muertes", "Bloques",
                    "Daño"), 40, y);
            for (MatchEnd.PlayerResult r : end.results()) {
                String linea = String.format("%-16s  %-16s  %4d   %6d   %6d   %6d   %5d",
                        nombreDe(r.playerId()), tituloDe(r.playerId()), r.kills(),
                        r.crystals(), r.deaths(), r.blocksBroken(), r.damageDealt());
                font.draw(batch, linea, 40, y - 24);
                y -= 24;
            }
        }
        MatchStart start = session.matchStart();
        if (start != null) {
            font.setColor(GameView.Palette.WALL_TOP);
            font.draw(batch, "Semilla: " + start.seed(), 40, y - 30);
            y -= 30;
        }
        // F4 M8 (doc 16 §M8): rango local con nombre (profile.json); sin
        // perfil inyectado (tests) la línea se omite.
        if (profile != null) {
            font.setColor(GameView.Palette.BONUS_BOOSTER);
            font.draw(batch, "Rango: " + profile.rankName() + "   victorias "
                    + profile.wins() + "   partidas " + profile.matches(), 40, y - 24);
        }
        font.setColor(GameView.Palette.GLOW);
        // Revancha (F3 fase 7): R/ENTER/SPACE vuelve al lobby ya listo (el
        // servidor arranca la cuenta cuando los tres la piden); ESC sale de
        // la sala y vuelve al menú de salas.
        font.draw(batch, "R / ENTER / SPACE: revancha    ESC: salir de la sala", 40, 40);
        batch.end();
        if (Gdx.input.isKeyJustPressed(Input.Keys.R)
                || Gdx.input.isKeyJustPressed(Input.Keys.ENTER)
                || Gdx.input.isKeyJustPressed(Input.Keys.SPACE)) {
            session.requestRematch();
            session.dismissGameOver();
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            session.leaveRoom();
        }
    }

    /**
     * Título que ganó un jugador (F4 M8, doc 16 §M8): del evento
     * {@code AWARDS_COMPUTED} que el servidor difundió antes del {@code
     * MatchEnd}. Sin premio (interruptor {@code awards} apagado, servidor
     * que no lo envió o código desconocido) va un guion ASCII — la fuente
     * bitmap no tiene glifo de raya larga.
     *
     * @param playerId id del jugador
     * @return nombre del título ({@link AwardTitle#displayName()}) o "-"
     */
    private String tituloDe(int playerId) {
        for (GameEventMsg.Award a : session.awards()) {
            if (a.heroId() == playerId) {
                AwardTitle titulo = AwardTitle.fromCode(a.titleCode());
                return titulo != null ? titulo.displayName() : "-";
            }
        }
        return "-";
    }

    /**
     * Registra la partida en el perfil local (F4 M8, doc 16 §M8): una
     * partida, una victoria si el jugador local ganó y los cristales que
     * depositó. Un fallo de disco no corta el juego (queda en el log): el
     * perfil es cosmetología local, no estado de partida.
     *
     * @param end el {@code MatchEnd} recién recibido
     */
    private void registrarPerfil(MatchEnd end) {
        if (profile == null) {
            return; // sin perfil inyectado (tests): no se registra nada
        }
        int cristales = 0;
        for (MatchEnd.PlayerResult r : end.results()) {
            if (r.playerId() == session.localId()) {
                cristales = r.crystals();
                break;
            }
        }
        profile.recordMatch(end.winnerId() == session.localId(), cristales);
        try {
            profile.save();
        } catch (IOException e) {
            Gdx.app.log(OnlineView.class.getName(),
                    "profile.json no se pudo guardar: " + e);
        }
    }

    // ------------------------------------------------------------------
    // Lobby: input y estado
    // ------------------------------------------------------------------

    private RoomUpdate.RoomPlayer meEn(RoomUpdate room) {
        if (room == null) {
            return null;
        }
        for (RoomUpdate.RoomPlayer p : room.players()) {
            if (p.id() == session.localId()) {
                nombresPorId.put(p.id(), p.name());
                return p;
            }
        }
        return null;
    }

    private RoomUpdate.RoomPlayer porSlot(RoomUpdate room, int slot) {
        for (RoomUpdate.RoomPlayer p : room.players()) {
            if (p.slot() == slot) {
                nombresPorId.put(p.id(), p.name());
                return p;
            }
        }
        return null;
    }

    /** Los cursores se anclan al estado del servidor cada fotograma. */
    private void sincronizarCursos(RoomUpdate room, RoomUpdate.RoomPlayer me) {
        if (me != null && me.heroClass() != null) {
            classCursor = indiceClase(me.heroClass());
        }
        if (room != null) {
            styleCursor = indiceEstilo(room.mapStyle());
            modeCursor = indiceModo(room.mode());
            mutatorCursor = indiceMutador(room.mutator());
        }
    }

    private void procesarInputLobby(RoomUpdate room, RoomUpdate.RoomPlayer me) {
        boolean soyHost = me != null && me.isHost();
        // Panel de interruptores --dev (F4 fase 5, doc 16 §2): solo el
        // anfitrión y solo si el servidor arrancó con --dev. Abierto, se
        // come el resto del input del lobby (ESC sigue saliendo de la sala).
        boolean panelAbierto = devPanelOpen && soyHost && session.devMode() && room != null;
        if (panelAbierto) {
            procesarPanelDev(room);
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            // ESC sale de la sala y vuelve al menú de salas (F3 fase 7);
            // antes cerraba la aplicación. Salir del todo es ESC desde el
            // menú.
            session.leaveRoom();
            return;
        }
        // P abre/cierra el panel --dev (anfitrión + servidor --dev).
        if (soyHost && session.devMode() && room != null
                && Gdx.input.isKeyJustPressed(Input.Keys.P)) {
            devPanelOpen = !devPanelOpen;
            if (audio != null) {
                audio.playUi(SfxMap.UiCue.CLICK);
            }
        }
        if (panelAbierto) {
            return;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.A) || Gdx.input.isKeyJustPressed(Input.Keys.LEFT)) {
            classCursor = (classCursor + CLASES.length - 1) % CLASES.length;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.D) || Gdx.input.isKeyJustPressed(Input.Keys.RIGHT)) {
            classCursor = (classCursor + 1) % CLASES.length;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.J)
                || Gdx.input.isKeyJustPressed(Input.Keys.ENTER)) {
            session.send(new ChooseClass(CLASES[classCursor]));
            if (audio != null) {
                audio.playUi(SfxMap.UiCue.CLICK);
            }
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.R) && me != null) {
            session.send(new ReadyToggle(!me.ready()));
            if (audio != null) {
                audio.playUi(SfxMap.UiCue.READY);
            }
        }
        if (soyHost) {
            if (Gdx.input.isKeyJustPressed(Input.Keys.M)) {
                styleCursor = (styleCursor + 1) % ESTILOS.length;
                session.send(new ConfigureMatch(ESTILOS[styleCursor], MODOS[modeCursor]));
            }
            if (Gdx.input.isKeyJustPressed(Input.Keys.N)) {
                modeCursor = (modeCursor + 1) % MODOS.length;
                session.send(new ConfigureMatch(ESTILOS[styleCursor], MODOS[modeCursor]));
            }
            // Mutador (F4 fase 5, V6): solo con el flag M3 encendido —
            // con él apagado el servidor normaliza a NONE y el lobby no
            // mentiría mostrando un mutador que no se juega.
            if (room != null && room.features().mutators()
                    && Gdx.input.isKeyJustPressed(Input.Keys.V)) {
                mutatorCursor = (mutatorCursor + 1) % MUTADORES.length;
                session.send(new SetMatchOptions(room.features(), MUTADORES[mutatorCursor]));
                if (audio != null) {
                    audio.playUi(SfxMap.UiCue.CLICK);
                }
            }
        }
    }

    /**
     * Input del panel de interruptores --dev (F4 fase 5): A/D (o flechas)
     * mueve el selector, W/S/J/ENTER (o flechas arriba/abajo) alterna el
     * interruptor —el servidor manda y el {@code RoomUpdate} siguiente
     * refleja el estado real— y P cierra el panel.
     */
    private void procesarPanelDev(RoomUpdate room) {
        if (Gdx.input.isKeyJustPressed(Input.Keys.A) || Gdx.input.isKeyJustPressed(Input.Keys.LEFT)) {
            devSwitchCursor = (devSwitchCursor + SWITCHES_DEV.length - 1) % SWITCHES_DEV.length;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.D) || Gdx.input.isKeyJustPressed(Input.Keys.RIGHT)) {
            devSwitchCursor = (devSwitchCursor + 1) % SWITCHES_DEV.length;
        }
        boolean alternar = Gdx.input.isKeyJustPressed(Input.Keys.W)
                || Gdx.input.isKeyJustPressed(Input.Keys.UP)
                || Gdx.input.isKeyJustPressed(Input.Keys.S)
                || Gdx.input.isKeyJustPressed(Input.Keys.DOWN)
                || Gdx.input.isKeyJustPressed(Input.Keys.J)
                || Gdx.input.isKeyJustPressed(Input.Keys.ENTER);
        if (alternar) {
            // El bit del interruptor es el índice (mismo orden M1-M9 que
            // SWITCHES_DEV y que Features.mask()).
            Features nuevas = Features.fromMask(room.features().mask() ^ (1 << devSwitchCursor));
            session.send(new SetMatchOptions(nuevas, room.mutator()));
            if (audio != null) {
                audio.playUi(SfxMap.UiCue.CLICK);
            }
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.P)) {
            devPanelOpen = false;
        }
    }

    private void reconnect() {
        resetMatch();
        nombresPorId.clear();
        classCursor = 0;
        styleCursor = 0;
        modeCursor = 0;
        session.close();
        session = NetSession.connect(target, config.name(), config.key(), config.lagMillis());
    }

    private void resetMatch() {
        grid = null;
        matchStart = null;
        prediction = null;
        effects = null;
        lastSentMask = -1;
        sequence = 0;
        facing = Direction.EAST;
        seenProjectiles.clear();
        shootSfxArmed = false;
        paused = false;
        countdownLeaderId = -1;
        countdownStartMillis = -1;
        suddenDeathStartMillis = -1;
        abilitySentMillis = -1;
        // Olas de ruido y aviso de sobrecarga (F4 M1/M2): partida anterior.
        noiseWaves.clear();
        surgeWarningMillis = -1;
        // Marca de líder (F4 M4): la partida anterior ya terminó.
        leaderId = -1;
        lastCountdownSeg = -1;
        if (audio != null) {
            audio.setCountdownDucking(false);
        }
    }

    // ------------------------------------------------------------------
    // Partida
    // ------------------------------------------------------------------

    private void renderMatch(float dt) {
        // F4 fase 4 (A4): menú de ajustes local abierto (ENTER desde la pausa).
        // El servidor manda: NetSession sigue recibiendo snapshots en su hilo,
        // así que no se pausa la partida — solo se deja de dibujar y leer el
        // match. Al cerrarse se reanuda con el último snapshot (la
        // reconciliación lo corrige).
        if (matchSettings != null) {
            matchSettings.render();
            return;
        }
        MatchStart m = session.matchStart();
        if (m == null) {
            batch.begin();
            font.setColor(GameView.Palette.GLOW);
            font.draw(batch, "Cargando mapa...", 0, Gdx.graphics.getHeight() - 40);
            batch.end();
            return;
        }
        // Revancha (F3 fase 5): tras GAME_OVER el jugador vuelve al lobby y
        // arranca otra partida con un MatchStart nuevo; la retícula y la
        // predicción de la partida anterior quedan obsoletas y hay que
        // reiniciarlas (sin esto se dibujaría el mapa viejo).
        if (grid == null || m != this.matchStart) {
            iniciarPartida(m);
        }
        long now = System.currentTimeMillis();
        SnapshotBuffer.Sample sample =
                session.snapshotBuffer().sample(now, DRAW_DELAY_MILLIS);
        updateMatch(dt, sample);
        updateAmbientAudio();
        drawMatch(sample);
    }

    /** Primer fotograma de partida: retícula local, predicción y spawn. */
    private void iniciarPartida(MatchStart m) {
        this.grid = CollisionGrid.fromMatchStart(m);
        this.matchStart = m;
        // Reglas de balance del mutador (F4 fase 5, V6, doc 16 §M3): la
        // niebla y el cono de visión de display las leen de aquí. El
        // servidor ya aplicó el mutador al mundo; aquí es solo coherencia
        // visual. Con Mutator.NONE equivale a GameConfig.
        this.matchRules = MatchRules.of(m.mutator());
        // Caja de jugos nueva (F4 fase 2): semilla de reloj (el ruido de
        // sacudidas y partículas no necesita ser determinista entre partidas,
        // sí ser inyectado — regla de oro 4).
        this.effects = new MatchEffects(System.nanoTime());
        HeroClass clase = claseElegida();
        this.prediction = new HeroPrediction(session.localId(), clase);
        int spawnIndex = session.localId() - 1;
        if (spawnIndex >= 0 && spawnIndex < m.spawns().size()) {
            MatchStart.Cell s = m.spawns().get(spawnIndex);
            prediction.onSpawn(s.col() + 0.5f, s.row() + 0.5f);
        }
        lastSentMask = -1;
        sequence = 0;
        facing = Direction.EAST;
        seenProjectiles.clear();
        shootSfxArmed = false;
        paused = false;
        // Banners y cooldown de la partida anterior (F3 fase 6): un
        // MatchStart nuevo es una partida nueva. Sin esto, la súbita de la
        // partida anterior podía sobrevivir una revancha rápida (la guarda
        // «restante <= 0» del banner de cuenta final lo protegía, pero la
        // de súbita no: un ganador que depositó pronto + revancha rápida
        // dejaba el banner viejo pintado).
        countdownLeaderId = -1;
        countdownStartMillis = -1;
        suddenDeathStartMillis = -1;
        abilitySentMillis = -1;
        // Olas de ruido y aviso de sobrecarga de la partida anterior (F4 M1/M2).
        noiseWaves.clear();
        surgeWarningMillis = -1;
        // Marca de líder de la partida anterior (F4 M4).
        leaderId = -1;
        // Audio de la cuenta anterior (F4): una revancha empieza sin
        // ducking ni tic-tac pendiente.
        lastCountdownSeg = -1;
        if (audio != null) {
            audio.setCountdownDucking(false);
        }
    }

    /** La clase del lobby; si no hay, el servidor usará Tirador por defecto. */
    private HeroClass claseElegida() {
        RoomUpdate room = session.latestRoomUpdate();
        if (room != null) {
            for (RoomUpdate.RoomPlayer p : room.players()) {
                if (p.id() == session.localId() && p.heroClass() != null) {
                    return p.heroClass();
                }
            }
        }
        return HeroClass.SHOOTER;
    }

    /** Intenciones de input, predicción local, reconciliación y eventos de red. */
    private void updateMatch(float dt, SnapshotBuffer.Sample sample) {
        // F4 fase 4: enfriamiento tras cerrar el menú de ajustes — no se lee
        // entrada para que la tecla de cierre no conmute la pausa ni dispare.
        if (matchInputLock > 0) {
            matchInputLock--;
            return;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            paused = !paused;
        }
        // F4 fase 4 (A4): desde la pausa, ENTER abre el menú de ajustes local
        // (volumen, pantalla completa, controles). No pausa la partida.
        if (paused && (Gdx.input.isKeyJustPressed(Input.Keys.ENTER)
                || Gdx.input.isKeyJustPressed(Input.Keys.NUMPAD_ENTER))) {
            openMatchSettings();
            return;
        }
        if (!paused) {
            int mask = 0;
            if (Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT)) {
                mask |= MoveIntent.WEST_BIT;
            }
            if (Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT)) {
                mask |= MoveIntent.EAST_BIT;
            }
            if (Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP)) {
                mask |= MoveIntent.NORTH_BIT;
            }
            if (Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN)) {
                mask |= MoveIntent.SOUTH_BIT;
            }
            if (mask != lastSentMask) {
                sequence++;
                session.send(new MoveIntent(mask, sequence));
                prediction.onIntentSent(mask, sequence);
                lastSentMask = mask;
                if (mask != 0) {
                    facing = directionFromMask(mask);
                }
            }
            if (Gdx.input.isKeyJustPressed(Input.Keys.J)) {
                session.send(new ShootIntent(facing));
            }
            if (Gdx.input.isKeyJustPressed(Input.Keys.K)) {
                session.send(new AbilityIntent(facing));
                // La barra de cooldown del HUD es una estimación display-only
                // desde esta pulsación (F3 fase 6); el servidor manda.
                abilitySentMillis = System.currentTimeMillis();
            }
            // M9 (doc 16 §M9): esquiva con Shift — tecla FIJA documentada en
            // ControlsHelp (el doc pide tecla fija, no configurable). Sin
            // predicción de SFX/polvo: nacen del evento DASH_USED del
            // servidor, así un dash rechazado (Tanque, cooldown, flag apagado)
            // no suena en el cliente. La dirección la resuelve el servidor
            // con la mirada del héroe.
            if (Gdx.input.isKeyJustPressed(Input.Keys.SHIFT_LEFT)
                    || Gdx.input.isKeyJustPressed(Input.Keys.SHIFT_RIGHT)) {
                session.send(new DashIntent());
            }
            prediction.advance(dt, grid);
            // reconciliación con el snapshot más reciente (el buffer guarda el retardo)
            Snapshot latest = session.snapshotBuffer().latest();
            if (latest != null) {
                for (Snapshot.SnapshotHero h : latest.heroes()) {
                    prediction.onSnapshot(h);
                }
            }
        }
        // Estados de guardia (F4 fase 2, S9): la transición a Persecución o
        // Búsqueda rebota su signo. Solo display: la detección la decide el
        // servidor (el estado ya viaja interpolado en la muestra).
        if (sample != null && effects != null) {
            for (SnapshotBuffer.InterpolatedGuard g : sample.guards()) {
                effects.onGuardState(g.id(), g.state());
            }
        }
        procesarEventos(sample);
        // Olas de ruido (F4 M1): el reloj de las olas es monotono (ns del
        // arranque del view), así que un salto del reloj de pared no las
        // borra ni las congela.
        noiseWaves.update(relojSegundos());
    }

    /**
     * Reloj monotono del cliente en segundos (epoch del view): lo usan las
     * olas de ruido (F4 M1), que expiran por edad y no por reloj de pared.
     *
     * @return segundos desde el arranque del view
     */
    private float relojSegundos() {
        return (System.nanoTime() - renderEpochNano) / 1_000_000_000f;
    }

    /**
     * Convierte los eventos de red en sonido (catálogo F4: {@link SfxMap}),
     * efectos visuales (F4 fase 2) y mantiene la retícula local y los banners.
     */
    private void procesarEventos(SnapshotBuffer.Sample sample) {
        for (GameEventMsg e : session.drainEvents()) {
            if (audio != null) {
                audio.playEvent(e, carriedLocal());
            }
            if (effects != null) {
                efectoDeEvento(e, sample);
            }
            switch (e.kind()) {
                case BLOCK_DESTROYED -> grid.setTile(e.col(), e.row(), FloorTile.INSTANCE);
                // Barril detonado (F4 M6): su casilla queda piso en la
                // retícula local, igual que un bloque roto (dibujo y
                // predicción lo ven; la detonación la decidió el servidor).
                case BARREL_EXPLODED -> grid.setTile(e.col(), e.row(), FloorTile.INSTANCE);
                // El muro artificial se marca en la retícula local: dibujo y
                // predicción lo ven (F3 fase 3; sin esto el muro del
                // Saboteador sería invisible en modo online).
                case WALL_PLACED -> grid.setTile(e.col(), e.row(), ArtificialWall.INSTANCE);
                // Cuenta final (F3 fase 5, RF-22): arranca/cancela el banner
                // y el ducking (F4: la música de partida baja al 40 % y sube
                // la capa intensa, doc 06 §6.3).
                case COUNTDOWN_STARTED -> {
                    countdownLeaderId = e.heroId();
                    countdownStartMillis = System.currentTimeMillis();
                    lastCountdownSeg = -1;
                    if (audio != null) {
                        audio.setCountdownDucking(true);
                    }
                }
                case COUNTDOWN_CANCELLED -> {
                    countdownLeaderId = -1;
                    countdownStartMillis = -1;
                    if (audio != null) {
                        audio.setCountdownDucking(false);
                    }
                }
                // Muerte súbita (F3 fase 6; ambig. 3 de 01 §3): banner con
                // reloj local (solo display); el ducking y la alarma comparten
                // el tratamiento de la cuenta final (F4).
                case SUDDEN_DEATH -> {
                    suddenDeathStartMillis = System.currentTimeMillis();
                    if (audio != null) {
                        audio.setCountdownDucking(true);
                    }
                }
                // Ruido (F4 M1, doc 16 §M1): la ola es solo display (el
                // cliente dibuja ondas tenues en el punto); la reacción de los
                // guardias la decidió el servidor y viaja en el snapshot.
                case NOISE_EMITTED -> noiseWaves.spawn(e.col() + 0.5f, e.row() + 0.5f,
                        e.radius(), relojSegundos());
                // Sobrecarga (F4 M2, doc 16 §M2): banner con reloj local y
                // luz roja pulsante en el Núcleo; el SURGE_FIRED la apaga.
                case SURGE_WARNING -> surgeWarningMillis = System.currentTimeMillis();
                case SURGE_FIRED -> surgeWarningMillis = -1;
                // Líder marcado (F4 M4, doc 16 §M4): flecha pulsante de borde
                // hacia el líder y objetivo «Marcado» sobre su cabeza. Solo
                // display —el total y el umbral los decide el servidor—.
                case LEADER_MARKED -> leaderId = e.heroId();
                case LEADER_CLEARED -> leaderId = -1;
                default -> { /* resto de tipos: el sonido lo da SfxMap; el cliente no decide lógica */ }
            }
        }
        // El disparo no emite evento: lo detecta el nacimiento de un
        // proyectil en la muestra interpolada (igual que en F1).
        if (sample != null) {
            if (!shootSfxArmed) {
                for (SnapshotBuffer.InterpolatedProjectile p : sample.projectiles()) {
                    seenProjectiles.add(p.id());
                }
                shootSfxArmed = true;
            } else {
                for (SnapshotBuffer.InterpolatedProjectile p : sample.projectiles()) {
                    if (seenProjectiles.add(p.id())) {
                        if (audio != null) {
                            audio.playNamed("shoot");
                        }
                        // Fogonazo del disparo (S3, F4 fase 2) en la posición
                        // y dirección interpoladas del proyectil recién visto.
                        if (effects != null) {
                            effects.onShot(p.x(), p.y(),
                                    p.direction().dx(), p.direction().dy());
                        }
                    }
                }
            }
        }
    }

    /**
     * Mapea los eventos de red a efectos visuales (F4 fase 2; solo display:
     * daño, muerte y recogida los decidió el servidor). El número flotante
     * de daño sale sobre la víctima (sea el héroe local o un rival); el
     * destello y la sacudida solo si la víctima es el héroe local.
     *
     * @param e evento del servidor
     * @param sample muestra interpolada del fotograma (posiciones de los
     *               héroes remotos; puede ser {@code null} al inicio)
     */
    private void efectoDeEvento(GameEventMsg e, SnapshotBuffer.Sample sample) {
        boolean local = e.heroId() == session.localId();
        switch (e.kind()) {
            case HERO_DAMAGED -> {
                float[] pos = heroPos(e.heroId(), sample);
                if (pos != null) {
                    effects.onHeroDamaged(pos[0], pos[1], e.damage(), local);
                }
            }
            case HERO_DIED -> {
                float[] pos = heroPos(e.heroId(), sample);
                if (pos != null) {
                    effects.onHeroDied(pos[0], pos[1], local);
                }
            }
            case TRAP_EXPLODED -> effects.onTrapExploded(e.col(), e.row());
            // Barril (F4 M6, doc 16 §M6): misma sacudida y estallido que la
            // trampa — es la misma explosión de radio 1.5 con más daño.
            case BARREL_EXPLODED -> effects.onTrapExploded(e.col(), e.row());
            case BLOCK_DESTROYED -> effects.onBlockDestroyed(e.col(), e.row());
            case CRYSTAL_PICKED -> {
                if (local) {
                    float[] pos = heroPos(session.localId(), sample);
                    if (pos != null) {
                        effects.onCrystalPicked(pos[0], pos[1]);
                    }
                }
            }
            // M9 (doc 16 §M9): polvo del salto corto en la posición del
            // héroe (local o remoto). El SFX (dash_whoosh) ya lo pone
            // SfxMap; aquí solo el gesto visual.
            case DASH_USED -> {
                float[] pos = heroPos(e.heroId(), sample);
                if (pos != null) {
                    effects.onDash(pos[0], pos[1]);
                }
            }
            default -> { /* el resto los cubre el sonido de SfxMap */ }
        }
    }

    /**
     * Posición (casillas) del héroe con id dado: la predicción para el héroe
     * local (sin el retardo de dibujo) o la muestra interpolada para los
     * remotos; {@code null} si no está en ninguna (aún sin snapshot).
     *
     * @param heroId id del héroe
     * @param sample muestra interpolada del fotograma
     * @return {@code [x, y]} en casillas del modelo, o {@code null}
     */
    private float[] heroPos(int heroId, SnapshotBuffer.Sample sample) {
        if (heroId == session.localId() && prediction != null && prediction.hasPosition()) {
            return new float[] {prediction.x(), prediction.y()};
        }
        if (sample != null) {
            for (SnapshotBuffer.InterpolatedHero h : sample.heroes()) {
                if (h.id() == heroId) {
                    return new float[] {h.x(), h.y()};
                }
            }
        }
        return null;
    }

    /**
     * Música y sting por estado de sesión (F4): MENU en menús/lobby, MATCH
     * con fanfarria al empezar, sting de victoria/derrota una sola vez al
     * terminar. El ducking de la cuenta final lo gestionan los eventos
     * ({@link #procesarEventos}).
     */
    private void updateAudioState() {
        if (audio == null) {
            return;
        }
        NetSession.State st = session.state();
        if (st == lastAudioState) {
            return;
        }
        lastAudioState = st;
        switch (st) {
            case MATCH -> {
                audio.playMusic(GameAudio.MusicTrack.MATCH);
                audio.playUi(SfxMap.UiCue.MATCH_START);
            }
            // 3-2-1 previo al pitido inicial: un tic para marcar el compás.
            case COUNTDOWN -> audio.playUi(SfxMap.UiCue.TICK);
            case GAME_OVER -> {
                audio.setCountdownDucking(false);
                audio.updateAmbient(false, false);
                audio.playMusic(GameAudio.MusicTrack.NONE);
                MatchEnd end = session.matchEnd();
                if (end != null && end.winnerId() != MatchEnd.NO_WINNER) {
                    audio.playUi(end.winnerId() == session.localId()
                            ? SfxMap.UiCue.VICTORY
                            : SfxMap.UiCue.DEFEAT);
                }
            }
            default -> audio.playMusic(GameAudio.MusicTrack.MENU);
        }
    }

    /** Cristales que carga el héroe local (pitch de la recogida, S8). */
    private int carriedLocal() {
        Snapshot latest = session.snapshotBuffer().latest();
        if (latest == null) {
            return 0;
        }
        for (Snapshot.SnapshotHero h : latest.heroes()) {
            if (h.id() == session.localId()) {
                return h.carried();
            }
        }
        return 0;
    }

    /**
     * Sonidos ambiente por proximidad (F4): zumbido del Núcleo y persecución
     * de guardias cercana, calculados sobre el último snapshot (solo display;
     * los radio viven en {@link GameAudio}).
     */
    private void updateAmbientAudio() {
        if (audio == null || matchStart == null) {
            return;
        }
        Snapshot latest = session.snapshotBuffer().latest();
        if (latest == null) {
            return;
        }
        float hx = -1f;
        float hy = -1f;
        Snapshot.SnapshotHero localHero = null;
        for (Snapshot.SnapshotHero h : latest.heroes()) {
            if (h.id() == session.localId()) {
                localHero = h;
                hx = h.xTenths() / 10f;
                hy = h.yTenths() / 10f;
                break;
            }
        }
        if (hx < 0) {
            return;
        }
        boolean nearCore = Math.hypot(hx - matchStart.core().col(),
                hy - matchStart.core().row()) < GameAudio.CORE_HUM_RADIUS_TILES;
        boolean chaseNear = false;
        for (Snapshot.SnapshotGuard g : latest.guards()) {
            if (g.state() == GuardStateType.CHASE
                    && Math.hypot(g.xTenths() / 10f - hx, g.yTenths() / 10f - hy)
                            < GameAudio.CHASE_LOOP_RADIUS_TILES) {
                chaseNear = true;
                break;
            }
        }
        audio.updateAmbient(nearCore, chaseNear);
        // Latido de vida crítica (A11, F4 fase 2): el HP lo manda el snapshot
        // (autoridad del servidor); vivo y por debajo del umbral.
        int maxHp = prediction.heroClass() == null ? 100 : prediction.heroClass().maxHp();
        float frac = maxHp > 0
                ? Math.max(0, Math.min(maxHp, localHero.hp())) / (float) maxHp : 0f;
        audio.updateHeartbeat(localHero.state() != HeroState.DEAD
                && frac < Vignette.HP_THRESHOLD);
    }

    private void drawMatch(SnapshotBuffer.Sample sample) {
        int tile = GameConfig.TILE_SIZE;
        int cols = grid.cols();
        int rows = grid.rows();
        float worldW = cols * tile;
        float worldH = rows * tile;
        float heroScreenX = prediction.x() * tile;
        float heroScreenY = worldH - prediction.y() * tile;
        camera.follow(heroScreenX, heroScreenY, worldW, worldH,
                Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        // Sacudida de cámara (S2, F4 fase 2): offset decreciente por trauma²;
        // solo display, la simulación no lo conoce.
        float camX = camera.x() + effects.shakeOffsetX();
        float camY = camera.y() + effects.shakeOffsetY();
        int coreCol = matchStart.core().col();
        int coreRow = matchStart.core().row();

        batch.begin();
        // tiles
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                Tile tileObj = grid.tileAt(col, row);
                float sx = col * tile - camX;
                float sy = worldH - (row + 1) * tile - camY;
                if (sx < -tile || sx > Gdx.graphics.getWidth()
                        || sy < -tile || sy > Gdx.graphics.getHeight()) {
                    continue;
                }
                Color color;
                if (tileObj instanceof IndestructibleWall) {
                    color = GameView.Palette.WALL;
                } else if (tileObj instanceof DestructibleBlock) {
                    color = GameView.Palette.CRATE;
                } else if (tileObj instanceof ExplosiveBarrel) {
                    // barril explosivo (F4 M6): rojo óxido + banda oscura
                    color = GameView.Palette.BARREL;
                } else if (tileObj instanceof ArtificialWall) {
                    // muro del Saboteador: color de su clase (F3 fase 3)
                    color = GameView.claseColor(HeroClass.SABOTEUR);
                } else {
                    color = ((col + row) & 1) == 0 ? GameView.Palette.FLOOR_A
                            : GameView.Palette.FLOOR_B;
                    if (col == coreCol && row == coreRow) {
                        color = GameView.Palette.CRYSTAL;
                    }
                }
                batch.setColor(color);
                batch.draw(whiteSprite, sx, sy, tile, tile);
                if (tileObj instanceof IndestructibleWall || tileObj instanceof ArtificialWall) {
                    batch.setColor(GameView.Palette.WALL_TOP);
                    batch.draw(whiteSprite, sx, sy + tile - 5, tile, 5);
                }
                // banda del barril (F4 M6): placeholder del arte final
                if (tileObj instanceof ExplosiveBarrel) {
                    batch.setColor(GameView.Palette.BLACK);
                    batch.draw(whiteSprite, sx, sy + tile / 2f - 1.5f, tile, 3f);
                }
            }
        }
        // zonas de escape (F2: solo marca visual)
        for (java.util.List<MatchStart.Cell> zona : matchStart.zonas()) {
            for (MatchStart.Cell cell : zona) {
                float sx = cell.col() * tile - camX;
                float sy = worldH - (cell.row() + 1) * tile - camY;
                if (sx < -tile || sx > Gdx.graphics.getWidth()
                        || sy < -tile || sy > Gdx.graphics.getHeight()) {
                    continue;
                }
                batch.setColor(GameView.Palette.ZONE);
                batch.draw(whiteSprite, sx, sy, tile, tile);
            }
        }
        if (sample != null) {
            // Guardias, cono de visión y trampas (F3 fase 3). El cono es una
            // guía visual: la detección la decide el servidor (VisionSensor,
            // RF-08); aquí solo se refleja la mirada del guardia.
            drawGuardsAndCones(sample, tile, cols, rows, worldH, camX, camY);
            drawCameras(sample, tile, cols, rows, worldH, camX, camY);
            drawTraps(sample, tile, worldH, camX, camY);
            drawBonuses(sample, tile, worldH, camX, camY);
            // proyectiles interpolados
            batch.setColor(GameView.Palette.WHITE);
            for (SnapshotBuffer.InterpolatedProjectile p : sample.projectiles()) {
                float px = p.x() * tile - camX - 3f;
                float py = worldH - p.y() * tile - camY - 3f;
                batch.draw(whiteSprite, px, py, 6f, 6f);
            }
            // cristales (F3 fase 1): no se interpolan — los sueltos están
            // quietos y los llevados siguen a su portador (el servidor los
            // reubica); se dibujan desde el snapshot de referencia.
            // M5 (F4, doc 16 §M5): el cristal mayor suelto se pinta más
            // grande («vale 3, pesa 3» a la vista); el llevado conserva su
            // tamaño —su «brilla como tres» lo aporta el halo, que ya crece
            // porque carried viaja en unidades de peso desde V7—.
            float crystalSize = tile * 0.3f;
            for (Snapshot.SnapshotCrystal c : sample.reference().crystals()) {
                boolean carried = c.carrierId() >= 0;
                float cx = c.xTenths() / 10f * tile - camX;
                float cy = worldH - c.yTenths() / 10f * tile - camY;
                float size = carried ? crystalSize * 0.7f : crystalSize;
                if (!carried && c.kind() == Crystal.KIND_MAYOR) {
                    size *= 1.6f;
                }
                float lift = carried ? tile * 0.45f : 0f;
                // borde oscuro: la casilla del Núcleo ya se pinta CRYSTAL
                // (arte final: F4)
                batch.setColor(GameView.Palette.BLACK);
                batch.draw(whiteSprite, cx - size / 2f - 2f, cy - size / 2f + lift - 2f,
                        size + 4f, size + 4f);
                batch.setColor(GameView.Palette.CRYSTAL.r, GameView.Palette.CRYSTAL.g,
                        GameView.Palette.CRYSTAL.b, carried ? 0.75f : 1f);
                batch.draw(whiteSprite, cx - size / 2f, cy - size / 2f + lift, size, size);
            }
            // héroes remotos interpolados (el local se dibuja con la predicción)
            float heroSize = tile * 0.6f;
            for (SnapshotBuffer.InterpolatedHero h : sample.heroes()) {
                if (h.id() == session.localId()) {
                    continue;
                }
                float hx = h.x() * tile - camX;
                float hy = worldH - h.y() * tile - camY;
                // halo de brillo del botín (RF-13): crece con los cristales.
                // Con camuflaje (RF-20) no hay halo: el héroe queda oculto.
                if (h.carried() > 0 && !h.camouflaged()) {
                    // glowMul del mutador (F4 fase 5, doc 16 §M3 APAGON):
                    // con él el botín brilla menos y la niebla lo oculta más.
                    float glow = GameConfig.glowRadius(h.carried()) * matchRules.glowMul() * tile;
                    batch.setColor(GameView.Palette.GLOW.r, GameView.Palette.GLOW.g,
                            GameView.Palette.GLOW.b, 0.35f);
                    batch.draw(whiteSprite, hx - glow / 2f, hy - glow / 2f, glow, glow);
                }
                Color c = claseColor(h.heroClass());
                // camuflaje: translúcido (la «niebla» de RF-20 es el
                // oscurecimiento simple de la decisión 10 — el héroe oculto
                // apenas se dibuja)
                float alpha = h.camouflaged() ? 0.35f : alphaFor(h.state());
                batch.setColor(c.r, c.g, c.b, alpha);
                batch.draw(whiteSprite, hx - heroSize / 2f, hy - heroSize / 2f, heroSize, heroSize);
                font.setColor(GameView.Palette.WHITE);
                font.draw(batch, nombreDe(h.id()), hx - 12, hy + heroSize / 2f + 12);
                // indicadores de efectos (F3 fase 6, diferidos de la fase 4)
                dibujarEfectos(hx, hy, heroSize,
                        HeroEffects.of(h.camouflaged(), h.boosterTicks() > 0,
                                h.superchargeTicks() > 0));
            }
        }
        // héroe local (predicción)
        if (prediction.hasPosition()) {
            float heroSize = tile * 0.6f;
            float lx = prediction.x() * tile - camX;
            float ly = worldH - prediction.y() * tile - camY;
            // halo de brillo del botín local (RF-13); con camuflaje (RF-20)
            // no hay halo: el héroe queda oculto
            Snapshot.SnapshotHero local = localHero();
            int carried = local == null ? 0 : local.carried();
            boolean camouflaged = local != null && local.camouflaged();
            if (carried > 0 && !camouflaged) {
                float glow = GameConfig.glowRadius(carried) * matchRules.glowMul() * tile;
                batch.setColor(GameView.Palette.GLOW.r, GameView.Palette.GLOW.g,
                        GameView.Palette.GLOW.b, 0.35f);
                batch.draw(whiteSprite, lx - glow / 2f, ly - glow / 2f, glow, glow);
            }
            Color c = claseColor(prediction.heroClass());
            float alpha = prediction.isDimmed() ? 0.4f : (camouflaged ? 0.35f : 1f);
            batch.setColor(c.r, c.g, c.b, alpha);
            batch.draw(whiteSprite, lx - heroSize / 2f, ly - heroSize / 2f, heroSize, heroSize);
            font.setColor(GameView.Palette.WHITE);
            font.draw(batch, config.name(), lx - 12, ly + heroSize / 2f + 12);
            // indicadores de efectos (F3 fase 6, diferidos de la fase 4)
            dibujarEfectos(lx, ly, heroSize,
                    HeroEffects.of(camouflaged,
                            local != null && local.boosterTicks() > 0,
                            local != null && local.superchargeTicks() > 0));
            // destello blanco de daño (S1, F4 fase 2): encima del héroe local
            effects.drawFlash(batch, whiteSprite, lx, ly, heroSize);
        }
        // Niebla de guerra con luces (A1, F4 fase 3): la rampa base por
        // distancia al héroe local (decisión 10) + agujeros de luz de las
        // fuentes que brillan — rivales con cristales (radio glowRadius),
        // cristales sueltos y el Núcleo (resplandor con seno). Solo display.
        List<FogOfWar.Light> luces = new ArrayList<>();
        float elapsedSeg = (System.nanoTime() - renderEpochNano) / 1_000_000_000f;
        luces.add(new FogOfWar.Light(coreCol + 0.5f, coreRow + 0.5f,
                FogOfWar.coreLightRadius(elapsedSeg)));
        if (sample != null) {
            for (SnapshotBuffer.InterpolatedHero h : sample.heroes()) {
                // el héroe local es el centro de la niebla (no abre agujero);
                // un rival sin brillo (camuflado o sin cristales) tampoco: se oculta.
                if (h.id() == session.localId() || !h.alive() || h.camouflaged() || h.carried() <= 0) {
                    continue;
                }
                luces.add(new FogOfWar.Light(h.x(), h.y(),
                        GameConfig.glowRadius(h.carried()) * matchRules.glowMul()));
            }
            for (Snapshot.SnapshotCrystal c : sample.reference().crystals()) {
                if (c.carrierId() >= 0) {
                    continue; // los que lleva un héroe van en su agujero (glowRadius)
                }
                // M5 (F4, doc 16 §M5): el cristal mayor brilla más — abre un
                // agujero de luz más ancho que el de un cristal normal.
                float luzCristal = c.kind() == Crystal.KIND_MAYOR
                        ? FogOfWar.CRYSTAL_LIGHT_RADIUS * 1.4f
                        : FogOfWar.CRYSTAL_LIGHT_RADIUS;
                luces.add(new FogOfWar.Light(c.xTenths() / 10f, c.yTenths() / 10f,
                        luzCristal));
            }
        }
        dibujarNiebla(prediction.x(), prediction.y(), tile, cols, rows, worldH, camX, camY, luces);
        // partículas y números flotantes (S3 + A8, F4 fase 2): tras la niebla
        // para que se lean; espacio de mundo (siguen a la cámara con sacudida)
        effects.drawWorld(batch, whiteSprite, font, tile, camX, camY, worldH);
        // viñeta roja de vida crítica (A11, F4 fase 2): espacio de pantalla;
        // muerto, no hay latido que marcar
        Snapshot.SnapshotHero localH = localHero();
        if (localH == null || localH.state() != HeroState.DEAD) {
            effects.drawVignette(batch, whiteSprite, localHpFraction(),
                    Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        }
        hud();
        // minimapa (A2, F4 fase 3): espacio de pantalla, bajo los banners
        dibujarMinimap(sample, cols, rows);
        dibujarBannerCuentaFinal();
        dibujarBannerMuerteSubita();
        dibujarBannerSobrecarga();
        if (paused) {
            overlayPausa();
        }
        batch.end();
        // flecha de borde a la Zona de Escape (A3, F4 fase 3): pase
        // ShapeRenderer separado (tras batch.end() para no mezclar shaders);
        // en pausa no se dibuja.
        dibujarFlechaZona(tile, cols, rows, worldH, camX, camY);
        // olas de ruido (F4 M1, doc 16 §M1): círculos concéntricos tenues que
        // se expanden y apagan; mismo pase ShapeRenderer que la flecha.
        dibujarOlasRuido(tile, worldH, camX, camY);
        // luz roja pulsante del aviso de sobrecarga (F4 M2, doc 16 §M2):
        // sobre la niebla para que se vea desde lejos («ir o no ir al Núcleo»).
        dibujarLuzSobrecarga(tile, worldH, camX, camY);
        // marca de líder (F4 M4, doc 16 §M4): objetivo «Marcado» pulsante
        // sobre la cabeza del líder y —si está fuera de pantalla— flecha de
        // borde hacia él; mismo pase ShapeRenderer que la flecha de zona.
        dibujarMarcaLider(sample, tile, worldH, camX, camY);
    }

    /**
     * Niebla de guerra con luces (F3 fase 6, decisión 10 de {@code
     * PROMPT-F3.md}; luces A1 de F4 fase 3): oscurecimiento por casilla
     * según la distancia al héroe local ({@link FogOfWar#alphaAt(float)}),
     * al que restan los agujeros de luz de {@code lights} (rivales con
     * cristales, cristales sueltos y Núcleo). Se dibuja tras las entidades
     * del mundo y antes del HUD; el servidor no lo conoce (solo display: la
     * detección autoritativa la decide el servidor, RF-08/RF-20).
     *
     * @param heroX  columna del héroe local (unidades de casilla)
     * @param heroY  fila del héroe local (unidades de casilla)
     * @param tile   tamaño de casilla en píxeles
     * @param cols   columnas del mapa
     * @param rows   filas del mapa
     * @param worldH alto del mapa en píxeles (para voltear Y)
     * @param camX   desplazamiento X de la cámara en píxeles
     * @param camY   desplazamiento Y de la cámara en píxeles
     * @param lights fuentes de luz del fotograma (agujeros en la niebla)
     */
    private void dibujarNiebla(float heroX, float heroY, int tile, int cols, int rows,
            float worldH, float camX, float camY, List<FogOfWar.Light> lights) {
        int screenW = Gdx.graphics.getWidth();
        int screenH = Gdx.graphics.getHeight();
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                float dx = col + 0.5f - heroX;
                float dy = row + 0.5f - heroY;
                float alpha = FogOfWar.alphaAt((float) Math.sqrt(dx * dx + dy * dy),
                        col + 0.5f, row + 0.5f, lights);
                if (alpha <= 0.01f) {
                    continue; // dentro del radio completo: se ve todo
                }
                float sx = col * tile - camX;
                float sy = worldH - (row + 1) * tile - camY;
                if (sx < -tile || sx > screenW || sy < -tile || sy > screenH) {
                    continue;
                }
                batch.setColor(GameView.Palette.BLACK.r, GameView.Palette.BLACK.g,
                        GameView.Palette.BLACK.b, alpha);
                batch.draw(whiteSprite, sx, sy, tile, tile);
            }
        }
    }

    /**
     * Minimapa (A2, F4 fase 3): cuadro pequeño en la esquina inferior derecha
     * con la posición propia, las tres zonas de escape, los cristales sueltos,
     * el Núcleo y los rivales <b>solo si brillan</b> ({@link
     * Minimap#showsRival(int, boolean)}). Espacio de pantalla (batch, bajo los
     * banners); solo display a partir del snapshot.
     *
     * @param sample muestra interpolada del snapshot
     * @param cols   columnas del mapa
     * @param rows   filas del mapa
     */
    private void dibujarMinimap(SnapshotBuffer.Sample sample, int cols, int rows) {
        int screenW = Gdx.graphics.getWidth();
        float boxW = Minimap.WIDTH_PX;
        float boxH = Minimap.height(cols, rows);
        float bx = Minimap.left(screenW);
        float by = Minimap.bottom();
        // fondo translúcido + borde blanco
        batch.setColor(GameView.Palette.BLACK.r, GameView.Palette.BLACK.g,
                GameView.Palette.BLACK.b, 0.55f);
        batch.draw(whiteSprite, bx, by, boxW, boxH);
        batch.setColor(GameView.Palette.WHITE);
        batch.draw(whiteSprite, bx, by, boxW, 2f);
        batch.draw(whiteSprite, bx, by + boxH - 2f, boxW, 2f);
        batch.draw(whiteSprite, bx, by, 2f, boxH);
        batch.draw(whiteSprite, bx + boxW - 2f, by, 2f, boxH);
        float dot = Minimap.DOT_PX;
        // zonas de escape (las tres): cada celda en ZONE
        for (List<MatchStart.Cell> zona : matchStart.zonas()) {
            for (MatchStart.Cell c : zona) {
                batch.setColor(GameView.Palette.ZONE);
                batch.draw(whiteSprite,
                        bx + Minimap.px(c.col() + 0.5f, cols) - dot / 2f,
                        by + Minimap.py(c.row() + 0.5f, rows, boxH) - dot / 2f, dot, dot);
            }
        }
        // Núcleo: resplandor GLOW, un punto más grande que los cristales
        batch.setColor(GameView.Palette.GLOW);
        float coreDot = dot * 1.5f;
        batch.draw(whiteSprite,
                bx + Minimap.px(matchStart.core().col() + 0.5f, cols) - coreDot / 2f,
                by + Minimap.py(matchStart.core().row() + 0.5f, rows, boxH) - coreDot / 2f,
                coreDot, coreDot);
        // cristales sueltos y rivales que brillan dependen del snapshot;
        // sin snapshot aún (primeros fotogramas tras MatchStart) solo se
        // dibujan zonas, Núcleo y yo.
        if (sample != null) {
            // cristales sueltos (los que lleva un héroe van con él, no se pintan)
            batch.setColor(GameView.Palette.CRYSTAL);
            for (Snapshot.SnapshotCrystal c : sample.reference().crystals()) {
                if (c.carrierId() >= 0) {
                    continue;
                }
                // M5 (F4, doc 16 §M5): el cristal mayor se pinta con un punto
                // más grande en el minimapa.
                float dotCristal = c.kind() == Crystal.KIND_MAYOR ? dot * 1.5f : dot;
                batch.draw(whiteSprite,
                        bx + Minimap.px(c.xTenths() / 10f, cols) - dotCristal / 2f,
                        by + Minimap.py(c.yTenths() / 10f, rows, boxH) - dotCristal / 2f,
                        dotCristal, dotCristal);
            }
            // rivales que brillan (A2: solo si llevan cristales y no van camuflados)
            for (SnapshotBuffer.InterpolatedHero h : sample.heroes()) {
                if (h.id() == session.localId() || !h.alive()
                        || !Minimap.showsRival(h.carried(), h.camouflaged())) {
                    continue;
                }
                batch.setColor(claseColor(h.heroClass()));
                batch.draw(whiteSprite,
                        bx + Minimap.px(h.x(), cols) - dot / 2f,
                        by + Minimap.py(h.y(), rows, boxH) - dot / 2f, dot, dot);
            }
        }
        // yo (siempre): punto blanco un poco más grande
        batch.setColor(GameView.Palette.WHITE);
        float selfDot = dot * 1.3f;
        batch.draw(whiteSprite,
                bx + Minimap.px(prediction.x(), cols) - selfDot / 2f,
                by + Minimap.py(prediction.y(), rows, boxH) - selfDot / 2f, selfDot, selfDot);
    }

    /**
     * Flecha de borde a la Zona de Escape del jugador local (A3, F4 fase 3):
     * cuando la zona queda fuera de pantalla, un triángulo en el borde señala
     * la dirección ({@link EdgeArrow}); la lógica la comparte M4 (fase 7).
     * Pase {@link ShapeRenderer} separado (tras {@code batch.end()} para no
     * mezclar shaders en el mismo fotograma); en pausa no se dibuja.
     *
     * @param tile   tamaño de casilla en píxeles
     * @param cols   columnas del mapa
     * @param rows   filas del mapa
     * @param worldH alto del mapa en píxeles (para voltear Y)
     * @param camX   desplazamiento X de la cámara en píxeles
     * @param camY   desplazamiento Y de la cámara en píxeles
     */
    private void dibujarFlechaZona(int tile, int cols, int rows,
            float worldH, float camX, float camY) {
        if (paused) {
            return;
        }
        List<MatchStart.Cell> zona = matchStart.zonas().get(session.localId() - 1);
        if (zona == null || zona.isEmpty()) {
            return;
        }
        // centro de la zona propia (promedio de sus celdas, en casillas)
        float sumX = 0f;
        float sumY = 0f;
        for (MatchStart.Cell c : zona) {
            sumX += c.col() + 0.5f;
            sumY += c.row() + 0.5f;
        }
        float zoneWorldX = sumX / zona.size();
        float zoneWorldY = sumY / zona.size();
        // mundo → pantalla (la misma transformación que las entidades)
        float zoneScreenX = zoneWorldX * tile - camX;
        float zoneScreenY = worldH - zoneWorldY * tile - camY;
        float heroScreenX = prediction.x() * tile - camX;
        float heroScreenY = worldH - prediction.y() * tile - camY;
        EdgeArrow.Placement p = EdgeArrow.forTarget(heroScreenX, heroScreenY,
                zoneScreenX, zoneScreenY,
                Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), 28f);
        if (!p.visible()) {
            return;
        }
        // triángulo (punta + dos alas) apuntando a p.angleDeg() en Y-up
        double rad = Math.toRadians(p.angleDeg());
        double dirX = Math.cos(rad);
        double dirY = Math.sin(rad);
        double perX = -dirY;
        double perY = dirX;
        float size = 12f;
        float tipX = p.x() + (float) dirX * size;
        float tipY = p.y() + (float) dirY * size;
        float baseX = p.x() - (float) dirX * size * 0.6f;
        float baseY = p.y() - (float) dirY * size * 0.6f;
        float wing = size * 0.7f;
        shape.setProjectionMatrix(batch.getProjectionMatrix());
        shape.begin(ShapeRenderer.ShapeType.Filled);
        Color arrowColor = GameView.Palette.WHITE;
        shape.setColor(arrowColor.r, arrowColor.g, arrowColor.b, 0.9f);
        shape.triangle(tipX, tipY,
                baseX + (float) perX * wing, baseY + (float) perY * wing,
                baseX - (float) perX * wing, baseY - (float) perY * wing);
        shape.end();
    }

    /**
     * Olas de ruido (F4 M1, doc 16 §M1): círculos concéntricos tenues en el
     * punto de cada {@code NOISE_EMITTED} que se expanden hasta el radio del
     * ruido y se apagan. Solo display —la reacción de los guardias la decidió
     * el servidor— y van tras {@code batch.end()} (pase {@link ShapeRenderer}
     * como la flecha de zona). El color es {@link GameView.Palette#GLOW}
     * (el del Núcleo: «el sonido viaja», no «peligro»: eso es el «?» del
     * guardia).
     *
     * @param tile   tamaño de casilla en píxeles
     * @param worldH alto del mapa en píxeles (para voltear Y)
     * @param camX   desplazamiento X de la cámara en píxeles
     * @param camY   desplazamiento Y de la cámara en píxeles
     */
    private void dibujarOlasRuido(int tile, float worldH, float camX, float camY) {
        if (noiseWaves.isEmpty()) {
            return;
        }
        shape.setProjectionMatrix(batch.getProjectionMatrix());
        shape.begin(ShapeRenderer.ShapeType.Line);
        for (NoiseWaves.Wave w : noiseWaves.active(relojSegundos())) {
            float cx = w.x() * tile - camX;
            float cy = worldH - w.y() * tile - camY;
            float maxRadioPx = w.radius() * tile;
            // Tres anillos desfasados: el más viejo va de fuera hacia dentro
            // y todos se desvanecen con el progreso de la ola.
            for (int anillo = 0; anillo < NoiseWaves.RINGS; anillo++) {
                float fase = anillo / (float) NoiseWaves.RINGS;
                float progreso = Math.max(0f, w.progress() - fase * 0.25f);
                float radioPx = maxRadioPx * (0.25f + 0.75f * progreso);
                float alpha = (1f - w.progress()) * 0.45f;
                if (alpha <= 0.01f || radioPx <= 1f) {
                    continue;
                }
                Color glow = GameView.Palette.GLOW;
                shape.setColor(glow.r, glow.g, glow.b, alpha);
                shape.circle(cx, cy, radioPx);
            }
        }
        shape.end();
    }

    /**
     * Luz roja pulsante del aviso de sobrecarga (F4 M2, doc 16 §M2): un
     * círculo rojo translúcido sobre el Núcleo que late mientras dura el
     * aviso ({@code SURGE_WARNING} → {@code SURGE_FIRED}). Solo display: la
     * programación la lleva el servidor. Va tras {@code batch.end()} para
     * verse por encima de la niebla («elegir ir o no ir al Núcleo» es la
     * decisión del aviso).
     *
     * @param tile   tamaño de casilla en píxeles
     * @param worldH alto del mapa en píxeles (para voltear Y)
     * @param camX   desplazamiento X de la cámara en píxeles
     * @param camY   desplazamiento Y de la cámara en píxeles
     */
    private void dibujarLuzSobrecarga(int tile, float worldH, float camX, float camY) {
        if (surgeWarningMillis < 0 || matchStart == null || paused) {
            return;
        }
        float cx = (matchStart.core().col() + 0.5f) * tile - camX;
        float cy = worldH - (matchStart.core().row() + 0.5f) * tile - camY;
        // Latido de ~1.5 Hz sobre el mismo epoch del pulso del resplandor.
        float t = relojSegundos();
        float pulso = 0.5f + 0.5f * (float) Math.sin(t * Math.PI * 3f);
        float radioPx = tile * (1.2f + 0.5f * pulso);
        shape.setProjectionMatrix(batch.getProjectionMatrix());
        shape.begin(ShapeRenderer.ShapeType.Filled);
        Color rojo = GameView.Palette.GUARD;
        shape.setColor(rojo.r, rojo.g, rojo.b, 0.25f + 0.25f * pulso);
        shape.circle(cx, cy, radioPx);
        shape.end();
    }

    /**
     * Marca de líder (F4 M4, doc 16 §M4): un objetivo «Marcado» pulsante en
     * GUARD sobre la cabeza del líder —anillo blanco + centro rojo— y, cuando
     * queda fuera de pantalla, una flecha pulsante de borde hacia él (misma
     * lógica que la flecha de zona, {@link EdgeArrow}, en rojo para
     * distinguirla de la blanca). Solo display: el total y el umbral los
     * decide el servidor ({@code LEADER_MARKED}/{@code LEADER_CLEARED}). Va
     * tras {@code batch.end()} (pase {@link ShapeRenderer}); en pausa no se
     * dibuja.
     *
     * @param sample muestra interpolada del fotograma (posición del líder
     *               remoto); puede ser {@code null} al inicio
     * @param tile   tamaño de casilla en píxeles
     * @param worldH alto del mapa en píxeles (para voltear Y)
     * @param camX   desplazamiento X de la cámara en píxeles
     * @param camY   desplazamiento Y de la cámara en píxeles
     */
    private void dibujarMarcaLider(SnapshotBuffer.Sample sample, int tile,
            float worldH, float camX, float camY) {
        if (paused || leaderId < 0 || matchStart == null) {
            return;
        }
        // Posición del líder en casillas: la predicción si es el héroe local
        // (él también ve su ícono «Marcado») o la muestra interpolada si es
        // un rival.
        float leaderWorldX;
        float leaderWorldY;
        if (leaderId == session.localId()) {
            leaderWorldX = prediction.x();
            leaderWorldY = prediction.y();
        } else if (sample == null) {
            return; // aún no hay snapshot interpolado que lo ubique
        } else {
            SnapshotBuffer.InterpolatedHero lider = null;
            for (SnapshotBuffer.InterpolatedHero h : sample.heroes()) {
                if (h.id() == leaderId) {
                    lider = h;
                    break;
                }
            }
            if (lider == null) {
                return; // no está en la muestra (aún sin snapshot de él)
            }
            leaderWorldX = lider.x();
            leaderWorldY = lider.y();
        }
        // mundo → pantalla (la misma transformación que las entidades)
        float lx = leaderWorldX * tile - camX;
        float ly = worldH - leaderWorldY * tile - camY;
        float screenW = Gdx.graphics.getWidth();
        float screenH = Gdx.graphics.getHeight();
        boolean enPantalla = lx >= 0 && lx <= screenW && ly >= 0 && ly <= screenH;
        // Pulso de ~1.2 Hz sobre el mismo epoch del resto de latidos.
        float pulso = 0.5f + 0.5f * (float) Math.sin(relojSegundos() * Math.PI * 2.4f);
        Color rojo = GameView.Palette.GUARD;
        shape.setProjectionMatrix(batch.getProjectionMatrix());
        shape.begin(ShapeRenderer.ShapeType.Filled);
        if (enPantalla) {
            // Objetivo «Marcado» sobre la cabeza: anillo rojo + centro blanco.
            float yIcono = ly + tile * 0.55f;
            float rExterno = 6f + 2f * pulso;
            shape.setColor(rojo.r, rojo.g, rojo.b, 0.85f);
            shape.circle(lx, yIcono, rExterno);
            shape.setColor(GameView.Palette.WHITE);
            shape.circle(lx, yIcono, rExterno * 0.45f);
        } else {
            // Flecha pulsante de borde hacia el líder (rota hacia su posición).
            float heroScreenX = prediction.x() * tile - camX;
            float heroScreenY = worldH - prediction.y() * tile - camY;
            EdgeArrow.Placement p = EdgeArrow.forTarget(heroScreenX, heroScreenY,
                    lx, ly, screenW, screenH, 28f);
            if (p.visible()) {
                double rad = Math.toRadians(p.angleDeg());
                double dirX = Math.cos(rad);
                double dirY = Math.sin(rad);
                double perX = -dirY;
                double perY = dirX;
                float size = 12f + 3f * pulso;
                float tipX = p.x() + (float) dirX * size;
                float tipY = p.y() + (float) dirY * size;
                float baseX = p.x() - (float) dirX * size * 0.6f;
                float baseY = p.y() - (float) dirY * size * 0.6f;
                float wing = size * 0.7f;
                shape.setColor(rojo.r, rojo.g, rojo.b, 0.55f + 0.4f * pulso);
                shape.triangle(tipX, tipY,
                        baseX + (float) perX * wing, baseY + (float) perY * wing,
                        baseX - (float) perX * wing, baseY - (float) perY * wing);
            }
        }
        shape.end();
    }

    /**
     * Puntos de los efectos de bonus activos (F3 fase 6, diferidos de la
     * fase 4): uno por efecto en el orden fijo de {@link HeroEffects},
     * sobre la cabeza del héroe (encima del nombre). Color del bonus
     * correspondiente ({@code GameView.Palette.BONUS_*}, placeholder hasta
     * el arte final de F4).
     *
     * @param hx       centro X del héroe en píxeles de pantalla
     * @param hy       centro Y del héroe en píxeles de pantalla
     * @param heroSize lado del héroe en píxeles (para separar del nombre)
     * @param efectos  índices activos de {@link HeroEffects}
     */
    private void dibujarEfectos(float hx, float hy, float heroSize, int[] efectos) {
        for (int i = 0; i < efectos.length; i++) {
            Color c = switch (efectos[i]) {
                case HeroEffects.BOOSTER -> GameView.Palette.BONUS_BOOSTER;
                case HeroEffects.SUPERCHARGER -> GameView.Palette.BONUS_SUPERCHARGER;
                default -> GameView.Palette.BONUS_CAMOUFLAGE;
            };
            batch.setColor(c);
            batch.draw(whiteSprite, hx - 9f + i * 8f, hy + heroSize / 2f + 26f, 6f, 6f);
        }
    }

    /**
     * Banner de la cuenta regresiva final (F3 fase 5, RF-22): «¡NOMBRE debe
     * conservar 10! 7…». Solo display: el restante se calcula con el reloj
     * local desde la llegada del {@code COUNTDOWN_STARTED} y la cuenta real
     * la lleva el servidor (el {@code MatchEnd} llega cuando termina). Se
     * limpia con {@code COUNTDOWN_CANCELLED} (un rival robó y el total bajó
     * de 10).
     */
    private void dibujarBannerCuentaFinal() {
        if (countdownLeaderId < 0 || countdownStartMillis < 0) {
            return;
        }
        float restante = GameConfig.FINAL_COUNTDOWN_SECONDS
                - (System.currentTimeMillis() - countdownStartMillis) / 1000f;
        if (restante <= 0) {
            // El servidor aún no mandó el MatchEnd (latencia): no mentir con
            // «0» fijado, el banner espera al cierre real.
            return;
        }
        // Tic-tac de segundo (F4, solo display): suena una vez por segundo
        // pintado, no cada fotograma.
        int seg = (int) Math.ceil(restante);
        if (seg != lastCountdownSeg) {
            lastCountdownSeg = seg;
            if (audio != null) {
                audio.playUi(SfxMap.UiCue.TICK);
            }
        }
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        // Cuenta final dramática (S7, F4 fase 2): borde rojo pulsante +
        // número grande centrado (el tic-tac ya suena por segundo arriba).
        effects.drawCountdownBorder(batch, whiteSprite, w, h);
        String numero = String.valueOf(seg);
        bigFont.setColor(GameView.Palette.GUARD);
        bigFont.draw(batch, numero, w / 2f - numero.length() * 11f, h / 2f + 16f);
        font.setColor(GameView.Palette.GLOW);
        String texto = "¡" + nombreDe(countdownLeaderId) + " debe conservar!  "
                + seg + "…";
        font.draw(batch, texto, w / 2f - texto.length() * 4f, h - 26);
    }

    /**
     * Banner de muerte súbita (F3 fase 6; ambig. 3 de {@code 01} §3):
     * «¡MUERTE SÚBITA!  N…» cuando el límite global terminó con empate en
     * la cabeza de depositados. Solo display: el restante se calcula con el
     * reloj local desde la llegada del {@code SUDDEN_DEATH} y la prórroga
     * real la lleva el servidor (el {@code MatchEnd} llega cuando termina).
     * Nunca se solapa con el banner de la cuenta final: la súbita solo
     * arranca sin cuenta activa ({@code ExtractionVictory.update}).
     */
    private void dibujarBannerMuerteSubita() {
        if (suddenDeathStartMillis < 0) {
            return;
        }
        float restante = GameConfig.SUDDEN_DEATH_SECONDS
                - (System.currentTimeMillis() - suddenDeathStartMillis) / 1000f;
        if (restante <= 0) {
            // El servidor aún no mandó el MatchEnd (latencia): no mentir con
            // «0» fijado, el banner espera al cierre real (igual que la
            // cuenta final).
            return;
        }
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        // Borde pulsante y número grande (S7, F4 fase 2): la súbita comparte
        // el tratamiento dramático de la cuenta final.
        effects.drawCountdownBorder(batch, whiteSprite, w, h);
        String numero = String.valueOf((int) Math.ceil(restante));
        bigFont.setColor(GameView.Palette.GUARD);
        bigFont.draw(batch, numero, w / 2f - numero.length() * 11f, h / 2f + 16f);
        font.setColor(GameView.Palette.GLOW);
        String texto = "¡MUERTE SÚBITA!  " + (int) Math.ceil(restante) + "…";
        font.draw(batch, texto, w / 2f - texto.length() * 4f, h - 26);
    }

    /**
     * Banner del aviso de sobrecarga del Núcleo (F4 M2, doc 16 §M2):
     * «⚠ SOBRECARGA DEL NÚCLEO — N…» mientras dura el aviso. Solo display:
     * el restante se calcula con el reloj local desde la llegada del
     * {@code SURGE_WARNING} (igual que la muerte súbita) y la programación
     * real la lleva el servidor —el {@code SURGE_FIRED} apaga el banner—.
     * El aviso dura {@value ve.ucab.crystalheist.rules.GameConfig#
     * SURGE_WARNING_SECONDS} s; si la latencia lo alarga, se muestra el
     * último segundo entero sin mentir con «0».
     */
    private void dibujarBannerSobrecarga() {
        if (surgeWarningMillis < 0) {
            return;
        }
        float restante = ve.ucab.crystalheist.rules.GameConfig.SURGE_WARNING_SECONDS
                - (System.currentTimeMillis() - surgeWarningMillis) / 1000f;
        if (restante <= 0) {
            return; // el SURGE_FIRED aún no llegó (latencia): no pintar «0»
        }
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        // Sin símbolos fuera del alfabeto de la bitmap font (¡ y … sí están):
        // la alerta la sostiene el color rojo y la luz pulsante del Núcleo.
        String texto = "¡SOBRECARGA DEL NÚCLEO!  " + (int) Math.ceil(restante) + "…";
        font.setColor(GameView.Palette.GUARD);
        // Un peldaño bajo el de la muerte súbita (h−26): si coinciden los dos
        // avisos, se leen sin solaparse.
        font.draw(batch, texto, w / 2f - texto.length() * 4f, h - 44);
    }

    /**
     * Dibuja los guardias y su cono de visión (F3 fase 3). El cono es una
     * guía puramente visual —la detección autoritativa la decide el servidor
     * ({@link ve.ucab.crystalheist.guard.VisionSensor}, RF-08)—: celdas
     * rojo translúcido a ≤ alcance del mutador ({@link MatchRules#
     * guardVisionRange()}, F4 fase 5: OIDO_FINE lo amplía) y dentro de
     * ±{@link GameConfig#GUARD_VISION_HALF_ANGLE_DEGREES} de la mirada, con
     * línea de vista por la retícula local (no atraviesa muros). Los guardias
     * muertos ({@code hp == 0}) se ocultan hasta su reaparición (05 §5).
     *
     * <p>El sabueso (F4 M7, {@code kind == 1}) <b>no tiene cono</b>: no ve —
     * detecta por ruido y brillo (doc 16 §M7)—, así que se pinta solo su
     * cuerpo, en violeta. Los signos «!»/«?» sí aplican: también reacciona a
     * ruidos y detecciones.</p>
     */
    private void drawGuardsAndCones(SnapshotBuffer.Sample sample, int tile, int cols, int rows,
            float worldH, float camX, float camY) {
        float range = matchRules.guardVisionRange();
        float coneCos = (float) Math.cos(
                Math.toRadians(GameConfig.GUARD_VISION_HALF_ANGLE_DEGREES));
        float guardSize = GameConfig.GUARD_SIZE * tile;
        int span = (int) Math.ceil(range);
        int screenW = Gdx.graphics.getWidth();
        int screenH = Gdx.graphics.getHeight();
        for (SnapshotBuffer.InterpolatedGuard g : sample.guards()) {
            if (g.hp() <= 0) {
                continue; // muerto: se oculta hasta reaparecer
            }
            if (g.kind() == 0) {
                // Cono de visión: solo el guardia común — el sabueso no ve
                // (F4 M7): detecta por ruido y brillo, sin cono que dibujar.
                int gcol = (int) Math.floor(g.x());
                int grow = (int) Math.floor(g.y());
                for (int row = Math.max(0, grow - span); row <= Math.min(rows - 1, grow + span); row++) {
                    for (int col = Math.max(0, gcol - span); col <= Math.min(cols - 1, gcol + span); col++) {
                        float ox = col + 0.5f - g.x();
                        float oy = row + 0.5f - g.y();
                        float dist = (float) Math.sqrt(ox * ox + oy * oy);
                        if (dist > range) {
                            continue;
                        }
                        if (dist > 0.01f) {
                            float cos = (ox * g.facingX() + oy * g.facingY()) / dist;
                            if (cos < coneCos) {
                                continue; // fuera del cono de 90°
                            }
                        }
                        if (!hasLineOfSight(gcol, grow, col, row)) {
                            continue; // muro entre medias: el cono no atraviesa
                        }
                        float sx = col * tile - camX;
                        float sy = worldH - (row + 1) * tile - camY;
                        if (sx < -tile || sx > screenW || sy < -tile || sy > screenH) {
                            continue;
                        }
                        batch.setColor(GameView.Palette.GUARD.r, GameView.Palette.GUARD.g,
                                GameView.Palette.GUARD.b, 0.16f);
                        batch.draw(whiteSprite, sx, sy, tile, tile);
                    }
                }
            }
            float gx = g.x() * tile - camX;
            float gy = worldH - g.y() * tile - camY;
            Color body = g.kind() == 1 ? GameView.Palette.SABUESO : GameView.Palette.GUARD;
            batch.setColor(GameView.Palette.BLACK);
            batch.draw(whiteSprite, gx - guardSize / 2f - 2f, gy - guardSize / 2f - 2f,
                    guardSize + 4f, guardSize + 4f);
            batch.setColor(body);
            batch.draw(whiteSprite, gx - guardSize / 2f, gy - guardSize / 2f,
                    guardSize, guardSize);
            // Signo de alerta (S9 de 07, F4 fase 2 con rebote): «!» en
            // Persecución, «?» en Búsqueda, sobre la cabeza del guardia. El
            // rebote salta en la transición de estado (MatchEffects); el
            // estado ya viaja en el snapshot y la detección la decide el
            // servidor. font.draw usa el color de la fuente, no el del batch.
            char alerta = symbolFor(g.state());
            if (alerta != '\0') {
                AlertBounce rebote = effects.bounceOf(g.id());
                float hop = rebote == null ? 0f : rebote.offsetY();
                font.setColor(alerta == '!' ? GameView.Palette.GUARD : GameView.Palette.TRAP);
                font.draw(batch, String.valueOf(alerta), gx - 3f,
                        gy + guardSize / 2f + 10f - hop);
            }
        }
    }

    /**
     * Dibuja las cámaras de seguridad y su cono giratorio (F4 M7, doc 16
     * §M7). El cono es guía visual —la detección autoritativa la decide el
     * servidor ({@link ve.ucab.crystalheist.guard.Camera})—: celdas blancas
     * translúcidas a ≤ {@link GameConfig#CAMERA_RANGE} casillas y dentro de
     * ±{@link GameConfig#CAMERA_CONE_HALF_ANGLE_DEGREES}° del eje, con línea
     * de vista por la retícula local. El ángulo del eje viaja en el snapshot
     * ({@code angleTenths}, décimas de grado); las cámaras no se interpolan
     * (están fijas en su muro y el giro es lento).
     *
     * @param sample muestra interpolada (el cono y el cuerpo salen del
     *               snapshot de referencia)
     * @param tile   tamaño de casilla en píxeles
     * @param cols   columnas de la retícula
     * @param rows   filas de la retícula
     * @param worldH alto del mundo en píxeles
     * @param camX   offset de cámara X (píxeles)
     * @param camY   offset de cámara Y (píxeles)
     */
    private void drawCameras(SnapshotBuffer.Sample sample, int tile, int cols, int rows,
            float worldH, float camX, float camY) {
        float range = GameConfig.CAMERA_RANGE;
        float coneCos = (float) Math.cos(
                Math.toRadians(GameConfig.CAMERA_CONE_HALF_ANGLE_DEGREES));
        int span = (int) Math.ceil(range);
        int screenW = Gdx.graphics.getWidth();
        int screenH = Gdx.graphics.getHeight();
        for (Snapshot.SnapshotCamera c : sample.reference().cameras()) {
            float cx = c.xTenths() / 10f;
            float cy = c.yTenths() / 10f;
            double rad = Math.toRadians(c.angleTenths() / 10f);
            float facingX = (float) Math.cos(rad);
            float facingY = (float) Math.sin(rad);
            int ccol = (int) Math.floor(cx);
            int crow = (int) Math.floor(cy);
            for (int row = Math.max(0, crow - span); row <= Math.min(rows - 1, crow + span); row++) {
                for (int col = Math.max(0, ccol - span); col <= Math.min(cols - 1, ccol + span); col++) {
                    float ox = col + 0.5f - cx;
                    float oy = row + 0.5f - cy;
                    float dist = (float) Math.sqrt(ox * ox + oy * oy);
                    if (dist > range) {
                        continue;
                    }
                    if (dist > 0.01f) {
                        float cos = (ox * facingX + oy * facingY) / dist;
                        if (cos < coneCos) {
                            continue; // fuera del cono de 120°
                        }
                    }
                    if (!hasLineOfSight(ccol, crow, col, row)) {
                        continue; // muro entre medias: el cono no atraviesa
                    }
                    float sx = col * tile - camX;
                    float sy = worldH - (row + 1) * tile - camY;
                    if (sx < -tile || sx > screenW || sy < -tile || sy > screenH) {
                        continue;
                    }
                    batch.setColor(GameView.Palette.WHITE.r, GameView.Palette.WHITE.g,
                            GameView.Palette.WHITE.b, 0.12f);
                    batch.draw(whiteSprite, sx, sy, tile, tile);
                }
            }
            // Cuerpo sobre el muro: caja blanca con lente negra (placeholder
            // del arte final).
            float bx = cx * tile - camX;
            float by = worldH - cy * tile - camY;
            float size = GameConfig.GUARD_SIZE * tile * 0.8f;
            batch.setColor(GameView.Palette.WHITE);
            batch.draw(whiteSprite, bx - size / 2f, by - size / 2f, size, size);
            batch.setColor(GameView.Palette.BLACK);
            float lens = size * 0.4f;
            batch.draw(whiteSprite, bx - lens / 2f, by - lens / 2f, lens, lens);
        }
    }

    /**
     * Signo de alerta sobre la cabeza de un guardia (S9 de {@code 07}; F4
     * fase 2 le añade el rebote de {@link AlertBounce} en la transición):
     * «!» en Persecución (el guardia te detectó y viene), «?» en Búsqueda
     * (va a tu última posición conocida) y nada en Patrulla. Solo refleja el
     * estado que ya viaja en el snapshot ({@code SnapshotGuard.state}); la
     * detección autoritativa la decide el servidor (RF-09).
     *
     * @param state estado del guardia en el snapshot
     * @return «!», «?» o {@code '\0'} si no hay alerta que mostrar
     */
    static char symbolFor(GuardStateType state) {
        if (state == null) {
            return '\0';
        }
        return switch (state) {
            case CHASE -> '!';
            case SEARCH -> '?';
            case PATROL -> '\0';
        };
    }

    /** Marcadores de trampa (F3 fase 3): no se interpolan, del snapshot de referencia. */
    private void drawTraps(SnapshotBuffer.Sample sample, int tile, float worldH,
            float camX, float camY) {
        float size = tile * 0.34f;
        int screenW = Gdx.graphics.getWidth();
        int screenH = Gdx.graphics.getHeight();
        for (Snapshot.SnapshotTrap t : sample.reference().traps()) {
            float tx = (t.col() + 0.5f) * tile - camX;
            float ty = worldH - (t.row() + 0.5f) * tile - camY;
            if (tx < -tile || tx > screenW || ty < -tile || ty > screenH) {
                continue;
            }
            batch.setColor(GameView.Palette.BLACK);
            batch.draw(whiteSprite, tx - size / 2f - 2f, ty - size / 2f - 2f, size + 4f, size + 4f);
            batch.setColor(GameView.Palette.TRAP);
            batch.draw(whiteSprite, tx - size / 2f, ty - size / 2f, size, size);
        }
    }

    /**
     * Dibuja los bonus sueltos del mapa (F3 fase 4, RF-18). Como las trampas,
     * no se interpolan: están quietos en la casilla donde cayó el bloque; se
     * leen del snapshot de referencia. Un color por tipo (los colores son
     * placeholders hasta el arte final, F4 / equipo).
     */
    private void drawBonuses(SnapshotBuffer.Sample sample, int tile, float worldH,
            float camX, float camY) {
        float size = tile * 0.34f;
        int screenW = Gdx.graphics.getWidth();
        int screenH = Gdx.graphics.getHeight();
        for (Snapshot.SnapshotBonus b : sample.reference().bonuses()) {
            float bx = b.xTenths() / 10f * tile - camX;
            float by = worldH - b.yTenths() / 10f * tile - camY;
            if (bx < -tile || bx > screenW || by < -tile || by > screenH) {
                continue;
            }
            // borde oscuro: distingue el bonus del piso en ambos tonos
            batch.setColor(GameView.Palette.BLACK);
            batch.draw(whiteSprite, bx - size / 2f - 2f, by - size / 2f - 2f, size + 4f, size + 4f);
            batch.setColor(GameView.bonusColor(b.typeCode()));
            batch.draw(whiteSprite, bx - size / 2f, by - size / 2f, size, size);
        }
    }

    /**
     * Línea de vista del cono en el cliente (solo guía visual; la detección
     * autoritativa vive en el servidor). Bresenham de la casilla del guardia a
     * la casilla objetivo: si alguna casilla distinta de la del guardia no es
     * transitable (muro, bloque o muro artificial), no hay línea de vista.
     */
    private boolean hasLineOfSight(int gcol, int grow, int col, int row) {
        if (gcol == col && grow == row) {
            return grid.isWalkable(col, row);
        }
        int dx = Math.abs(col - gcol);
        int dy = Math.abs(row - grow);
        int sx = gcol < col ? 1 : -1;
        int sy = grow < row ? 1 : -1;
        int err = dx - dy;
        int x = gcol;
        int y = grow;
        int steps = dx + dy + 2; // guarda de terminación: la línea siempre llega
        while (steps-- > 0) {
            int e2 = 2 * err;
            if (e2 > -dy) {
                err -= dy;
                x += sx;
            }
            if (e2 < dx) {
                err += dx;
                y += sy;
            }
            if (x < 0 || y < 0 || x >= grid.cols() || y >= grid.rows()
                    || !grid.isWalkable(x, y)) {
                return false;
            }
            if (x == col && y == row) {
                return true;
            }
        }
        return false;
    }

    /**
     * El héroe local según el snapshot más reciente (la predicción no lleva
     * cristales ni puntaje; 100 ms de retardo es invisible aquí), o
     * {@code null} si aún no llegó ninguno.
     */
    private Snapshot.SnapshotHero localHero() {
        Snapshot latest = session.snapshotBuffer().latest();
        if (latest == null) {
            return null;
        }
        for (Snapshot.SnapshotHero h : latest.heroes()) {
            if (h.id() == session.localId()) {
                return h;
            }
        }
        return null;
    }

    /**
     * Fracción de vida del héroe local (la predicción, reconciliada con el
     * snapshot): la usan la viñeta de vida crítica (A11) y el objetivo de la
     * barra con retraso (S6). Mismo criterio que el HUD.
     *
     * @return fracción en {@code [0, 1]}
     */
    private float localHpFraction() {
        int maxHp = prediction.heroClass() == null ? 100 : prediction.heroClass().maxHp();
        int hp = Math.max(0, Math.min(maxHp, prediction.hp()));
        return maxHp > 0 ? hp / (float) maxHp : 0f;
    }

    /**
     * HUD: nombre/clase, barra de vida (predicción), cooldown de habilidad
     * (estimación display-only desde el último {@code AbilityIntent} enviado
     * —F3 fase 6—; el servidor manda), cristales, depositados, respawn y
     * ping. Mismo layout que el HUD de {@link GameView} (modo solo).
     */
    private void hud() {
        int h = Gdx.graphics.getHeight();
        int w = Gdx.graphics.getWidth();
        float hudY = h - 16;
        font.setColor(prediction.heroClass() == null ? GameView.Palette.WHITE
                : claseColor(prediction.heroClass()));
        font.draw(batch, config.name() + " ("
                + (prediction.heroClass() == null ? "..." : nombreClase(prediction.heroClass())) + ")",
                8, hudY);
        int maxHp = prediction.heroClass() == null ? 100 : prediction.heroClass().maxHp();
        int hp = Math.max(0, Math.min(maxHp, prediction.hp()));
        float barW = 160f;
        batch.setColor(GameView.Palette.BLACK);
        batch.draw(whiteSprite, 8, hudY - 12, barW, 8);
        // copia roja con retraso (S6, F4 fase 2): se queda atrás cuando baja
        // la vida y la alcanza después; debajo de la barra principal
        batch.setColor(GameView.Palette.GUARD);
        batch.draw(whiteSprite, 8, hudY - 12, barW * effects.hpTrailFraction(), 8);
        batch.setColor(hp > maxHp / 3f ? GameView.Palette.FLOOR_A : GameView.Palette.GUARD);
        batch.draw(whiteSprite, 8, hudY - 12, barW * hp / (float) maxHp, 8);
        // Cooldown de habilidad (F3 fase 6): en el modo online el snapshot no
        // lleva el cooldown (cambiar el snapshot sería cambio de protocolo y
        // la VERSION 4 se queda hasta la fase 7); la barra es una estimación
        // display-only desde el último envio (mismo patrón que el reloj
        // local del banner de cuenta final). El servidor rechaza lo que no
        // toca y la estimación se reinicia con cada pulsación.
        float cdSeconds = prediction.heroClass() == null ? 0f
                : prediction.heroClass().abilityCooldownSeconds();
        float remaining = cooldownRemaining(cdSeconds, abilitySentMillis,
                System.currentTimeMillis());
        batch.setColor(GameView.Palette.BLACK);
        batch.draw(whiteSprite, 8, hudY - 26, barW, 8);
        batch.setColor(remaining <= 0f
                ? (prediction.heroClass() == null ? GameView.Palette.WHITE
                        : claseColor(prediction.heroClass()))
                : GameView.Palette.WALL_TOP);
        float filled = cdSeconds > 0f ? (1f - remaining / cdSeconds) : 1f;
        batch.draw(whiteSprite, 8, hudY - 26, barW * filled, 8);
        font.setColor(GameView.Palette.WHITE);
        font.draw(batch, remaining <= 0f ? "K listo" : String.format("K %.1f s", remaining),
                8 + barW + 8, hudY - 26);
        Snapshot.SnapshotHero local = localHero();
        int carried = local == null ? 0 : local.carried();
        if (carried > 0) {
            // font.draw usa el color de la fuente (font.setColor), no el del
            // batch: con batch.setColor el texto salía del color de la clase.
            font.setColor(GameView.Palette.CRYSTAL);
            font.draw(batch, "Cristales: " + carried, 8, hudY - 40);
        }
        if (local != null && local.deposited() > 0) {
            // WHITE y no ZONE: el teal de la zona (#2c4a5e) sobre el fondo
            // oscuro del HUD era casi ilegible (lo descubrió el recorrido
            // vivo: el contador ni el OCR lo leían). Un puntaje debe leerse.
            font.setColor(GameView.Palette.WHITE);
            font.draw(batch, "Depositados: " + local.deposited(), 8, hudY - 54);
        }
        if (local != null && local.state() == HeroState.DEAD && local.respawnTicks() > 0) {
            // cuenta de respawn (RF-17): ticks → segundos redondeando hacia
            // arriba para que el último segundo se vea como «1» y no como «0»
            int seconds = (int) Math.ceil(local.respawnTicks() / (float) GameConfig.TICK_RATE);
            font.setColor(GameView.Palette.GUARD);
            font.draw(batch, "Respawn en " + seconds + " s", 8, hudY - 68);
        }
        long ping = session.pingMillis();
        font.setColor(ping >= 0 && ping > 150 ? GameView.Palette.GUARD : GameView.Palette.WALL_TOP);
        font.draw(batch, ping >= 0 ? "PING " + ping + " ms" : "PING ...", w - 110, hudY);
        if (config.hasSimulatedLag()) {
            font.setColor(GameView.Palette.GLOW);
            font.draw(batch, "LAG " + config.lagMillis() + " ms", w - 205, hudY);
        }
    }

    /**
     * Abre el menú de ajustes local (F4 fase 4, A4) sobre la partida. Lo llama
     * {@link #updateMatch} con ENTER desde la pausa. No hace nada si no hay
     * mezcla inyectada o ya hay un menú abierto.
     */
    private void openMatchSettings() {
        if (audioMixer == null || matchSettings != null) {
            return;
        }
        matchSettings = new SettingsView(audioMixer, this::closeMatchSettings);
        matchSettings.create();
    }

    /**
     * Cierra el menú de ajustes y reanuda el match. El enfriamiento
     * ({@link #matchInputLock}) evita que la tecla de cierre la lea
     * {@link #updateMatch} como «conmutar pausa» o «mover/disparar».
     */
    private void closeMatchSettings() {
        matchSettings = null;
        matchInputLock = 2;
    }

    private void overlayPausa() {
        batch.setColor(0f, 0f, 0f, 0.7f);
        batch.draw(whiteSprite, 0f, 0f, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        int w = Gdx.graphics.getWidth();
        int y = Gdx.graphics.getHeight() - 300;
        font.setColor(GameView.Palette.WHITE);
        font.draw(batch, "PAUSA", w / 2f - 22, y);
        font.setColor(GameView.Palette.GLOW);
        for (String linea : new String[] {
            "WASD / flechas  mover",
            "J  disparar",
            "K  habilidad",
            "Enter  ajustes",
            "Esc  reanudar",
        }) {
            font.draw(batch, linea, w / 2f - 60, y - 30);
            y -= 18;
        }
    }

    private String nombreDe(int id) {
        String n = nombresPorId.get(id);
        return n == null ? "jugador " + id : n;
    }

    /**
     * Dirección de disparo desde la máscara de movimiento: si hay eje,
     * el dominante (misma convención que la colisión del {@code World});
     * sin movimiento se conserva el último.
     */
    /**
     * Opacidad de un héroe según su estado: los dormidos (desconectados) y
     * los muertos se dibujan translúcidos (DoD fase 3, punto 7). No basta
     * con {@code alive}: un héroe dormido sigue vivo, solo cambia su estado.
     *
     * @param state estado del héroe en el snapshot
     * @return 0.4f si está dormido o muerto, 1f si está activo
     */
    static float alphaFor(HeroState state) {
        return state == HeroState.DORMANT || state == HeroState.DEAD ? 0.4f : 1f;
    }

    /**
     * Segundos de cooldown restantes de la barra del HUD online (F3 fase 6):
     * estimación display-only desde el último {@code AbilityIntent} enviado
     * (el servidor manda y rechaza lo que no toca; la barra se reinicia con
     * cada pulsación, como el reloj local del banner de cuenta final).
     *
     * @param cooldownSeconds duración total del cooldown de la clase
     * @param sentMillis instante local del último envio ({@code -1} = nunca)
     * @param nowMillis reloj actual
     * @return segundos restantes en {@code [0, cooldownSeconds]} (0 = lista)
     */
    static float cooldownRemaining(float cooldownSeconds, long sentMillis, long nowMillis) {
        if (sentMillis < 0 || cooldownSeconds <= 0f) {
            return 0f;
        }
        float restante = cooldownSeconds - (nowMillis - sentMillis) / 1000f;
        return Math.max(0f, Math.min(cooldownSeconds, restante));
    }

    static Direction directionFromMask(int mask) {
        int mx = ((mask & MoveIntent.EAST_BIT) != 0 ? 1 : 0)
                - ((mask & MoveIntent.WEST_BIT) != 0 ? 1 : 0);
        int my = ((mask & MoveIntent.SOUTH_BIT) != 0 ? 1 : 0)
                - ((mask & MoveIntent.NORTH_BIT) != 0 ? 1 : 0);
        if (mx >= 1 && my == 0) {
            return Direction.EAST;
        }
        if (mx <= -1 && my == 0) {
            return Direction.WEST;
        }
        if (my >= 1 && mx == 0) {
            return Direction.SOUTH;
        }
        if (my <= -1 && mx == 0) {
            return Direction.NORTH;
        }
        if (mx != 0) {
            return mx > 0 ? Direction.EAST : Direction.WEST;
        }
        return Direction.SOUTH;
    }

    // ------------------------------------------------------------------
    // Texto (misma convención que GameView)
    // ------------------------------------------------------------------

    private static int indiceClase(HeroClass clase) {
        for (int i = 0; i < CLASES.length; i++) {
            if (CLASES[i] == clase) {
                return i;
            }
        }
        return 0;
    }

    private static int indiceEstilo(MapStyle estilo) {
        for (int i = 0; i < ESTILOS.length; i++) {
            if (ESTILOS[i] == estilo) {
                return i;
            }
        }
        return 0;
    }

    private static int indiceModo(GameMode modo) {
        for (int i = 0; i < MODOS.length; i++) {
            if (MODOS[i] == modo) {
                return i;
            }
        }
        return 0;
    }

    private static int indiceMutador(Mutator mutador) {
        for (int i = 0; i < MUTADORES.length; i++) {
            if (MUTADORES[i] == mutador) {
                return i;
            }
        }
        return 0;
    }

    private static String nombreClase(HeroClass clase) {
        return switch (clase) {
            case SHOOTER -> "Tirador";
            case TANK -> "Tanque";
            case SABOTEUR -> "Saboteador";
        };
    }

    private static Color claseColor(HeroClass clase) {
        return switch (clase) {
            case SHOOTER -> GameView.Palette.SHOOTER;
            case TANK -> GameView.Palette.TANK;
            case SABOTEUR -> GameView.Palette.SABOTEUR;
        };
    }
}
