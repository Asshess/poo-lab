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
import java.util.List;
import ve.ucab.crystalheist.net.RoomInfo;
import ve.ucab.crystalheist.net.RoomState;
import ve.ucab.crystalheist.net.RoomVisibility;

/**
 * Pantalla de selección de sala (F3 fase 7, doc 15 §3): partida rápida,
 * crear sala (pública/privada), unirse con código y lista de salas públicas.
 * La lógica vive en {@link RoomMenuForm} (probada sin libGDX); esta clase
 * solo la dibuja, traduce las teclas y habla con la {@link NetSession}.
 *
 * <p>Teclado: flechas ↑/↓ o TAB cambian de opción; ←/→ mueven el cursor de
 * la lista de públicas; {@code P} alterna la visibilidad al crear; se escribe
 * sobre el código en JOIN_ROOM; Retroceso borra; ENTER confirma la opción;
 * ESC sale de la aplicación.</p>
 *
 * <p>La lista de públicas se refresca sola cada ~3 s (el servidor manda; el
 * cliente solo refleja). Esta clase es un {@link InputProcessor} como {@link
 * ConnectView}: la crea {@link OnlineView} al entrar en {@code ROOM_MENU} y
 * la destruye al salir (devolviendo el teclado).</p>
 */
public final class RoomMenuView implements InputProcessor {

    /** Intervalo de refresco de la lista de públicas (doc 15 §6: ~3 s). */
    private static final long LIST_REFRESH_MILLIS = 3000;

    /** Máximo de salas públicas dibujadas a la vez (la lista es corta). */
    private static final int MAX_LIST_SHOWN = 5;

    private final NetSession session;
    private final String playerName;
    private final RoomMenuForm form = new RoomMenuForm();
    private SpriteBatch batch;
    private BitmapFont font;
    private Texture whiteSprite;
    private long lastListMillis;

    /**
     * @param session sesión de red (para pedir salas y leer errores/estado)
     * @param playerName nombre del jugador (para el encabezado)
     */
    public RoomMenuView(NetSession session, String playerName) {
        this.session = session;
        this.playerName = playerName;
    }

    /** Crea los recursos GL, toma el teclado y pide la primera lista. */
    public void create() {
        this.batch = new SpriteBatch();
        this.font = new BitmapFont();
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixmap.setColor(Color.WHITE);
        pixmap.fill();
        this.whiteSprite = new Texture(pixmap);
        pixmap.dispose();
        Gdx.input.setInputProcessor(this);
        this.lastListMillis = System.currentTimeMillis() - LIST_REFRESH_MILLIS;
        session.requestListRooms();
    }

    /** Dibuja el menú (768×448, misma paleta que el resto). */
    public void render() {
        // Refresco periódico de la lista de públicas y sincronización con la
        // última recibida del servidor (el cliente solo refleja; 15 §6).
        long now = System.currentTimeMillis();
        if (now - lastListMillis >= LIST_REFRESH_MILLIS) {
            session.requestListRooms();
            lastListMillis = now;
        }
        form.setPublicRooms(session.latestRoomList());

        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        Gdx.gl.glClearColor(GameView.Palette.BG.r, GameView.Palette.BG.g,
                GameView.Palette.BG.b, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        batch.begin();
        font.setColor(GameView.Palette.WHITE);
        font.draw(batch, "CRYSTAL HEIST", 16, h - 26);
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "Elige una sala", 16, h - 50);
        font.setColor(GameView.Palette.WALL_TOP);
        font.draw(batch, "Jugador: " + playerName, 16, h - 68);

        drawOption(w, h, RoomMenuForm.Field.QUICK_PLAY, h - 104,
                "Entrar a la primera sala pública con puesto libre");
        drawOption(w, h, RoomMenuForm.Field.CREATE_ROOM, h - 150,
                form.createVisibility() == RoomVisibility.PUBLIC
                        ? "Sala nueva que sale en la lista  ·  P: alternar"
                        : "Sala nueva solo con código  ·  P: alternar");
        drawOption(w, h, RoomMenuForm.Field.JOIN_ROOM, h - 196,
                "Código: " + codeDisplay() + (form.field() == RoomMenuForm.Field.JOIN_ROOM ? "_" : ""));
        drawOption(w, h, RoomMenuForm.Field.PUBLIC_LIST, h - 242,
                publicRoomsHint());

        // Lista de públicas (bajo la opción PUBLIC_LIST).
        drawPublicList(w, h);

        String error = session.errorMessage();
        if (error != null) {
            font.setColor(GameView.Palette.GUARD);
            font.draw(batch, error, 16, 64);
        }
        font.setColor(GameView.Palette.GLOW);
        font.draw(batch, "↑/↓ o TAB: opción    ENTER: elegir    P: pública/privada    ESC: salir",
                16, 28);
        batch.end();
    }

    /** Fila de una de las cuatro opciones (resaltada si tiene el cursor). */
    private void drawOption(int w, int h, RoomMenuForm.Field option, float y, String hint) {
        boolean selected = form.field() == option;
        float x = 16f;
        float rowW = w - 32f;
        float rowH = 38f;
        batch.setColor(selected ? GameView.Palette.GLOW : GameView.Palette.WALL);
        batch.draw(whiteSprite, x - 2, y - rowH + 8, rowW + 4, rowH + 4);
        batch.setColor(GameView.Palette.BG);
        batch.draw(whiteSprite, x, y - rowH + 10, rowW, rowH);
        font.setColor(selected ? GameView.Palette.GLOW : GameView.Palette.WHITE);
        String marker = selected ? "▶ " : "   ";
        font.draw(batch, marker + labelFor(option), x + 10, y - 12);
        font.setColor(GameView.Palette.WALL_TOP);
        font.draw(batch, hint, x + 40, y - 28);
    }

    /** Dibuja hasta {@link #MAX_LIST_SHOWN} salas públicas con su cursor. */
    private void drawPublicList(int w, int h) {
        List<RoomInfo> rooms = form.publicRooms();
        if (rooms.isEmpty()) {
            font.setColor(GameView.Palette.WALL_TOP);
            font.draw(batch, "(no hay salas públicas; crea una o usa la rápida)", 56, h - 268);
            return;
        }
        int shown = Math.min(rooms.size(), MAX_LIST_SHOWN);
        float y = h - 268;
        for (int i = 0; i < shown; i++) {
            RoomInfo room = rooms.get(i);
            boolean cursor = form.field() == RoomMenuForm.Field.PUBLIC_LIST
                    && i == form.listCursor();
            font.setColor(cursor ? GameView.Palette.GLOW : GameView.Palette.WALL_TOP);
            String marker = cursor ? "▶ " : "   ";
            String state = room.joinable() ? "abierta" : (room.state() == RoomState.IN_MATCH
                    ? "en partida" : "llena");
            font.draw(batch, marker + room.code() + "   " + room.players() + "/"
                    + room.maxPlayers() + "   " + state, 56, y - i * 18);
        }
        if (rooms.size() > shown) {
            font.setColor(GameView.Palette.WALL_TOP);
            font.draw(batch, "   … y " + (rooms.size() - shown) + " más", 56, y - shown * 18);
        }
    }

    private String codeDisplay() {
        String code = form.codeInput();
        return code.isEmpty() ? "(escribe 4 letras)" : code;
    }

    private String publicRoomsHint() {
        List<RoomInfo> rooms = form.publicRooms();
        if (rooms.isEmpty()) {
            return "Lista de salas públicas (vacía por ahora)";
        }
        RoomInfo sel = form.selectedRoom();
        return sel == null ? rooms.size() + " sala(s) pública(s)"
                : rooms.size() + " sala(s)  ·  " + sel.code() + " "
                        + sel.players() + "/" + sel.maxPlayers();
    }

    private String labelFor(RoomMenuForm.Field option) {
        return switch (option) {
            case QUICK_PLAY -> "Partida rápida";
            case CREATE_ROOM -> "Crear sala (" + RoomMenuForm.visibilityLabel(form.createVisibility()) + ")";
            case JOIN_ROOM -> "Unirse con código";
            case PUBLIC_LIST -> "Salas públicas";
        };
    }

    /** Confirma la opción actual: envía la petición correspondiente. */
    private void activate() {
        switch (form.field()) {
            case QUICK_PLAY -> session.requestQuickPlay();
            case CREATE_ROOM -> session.requestCreateRoom(form.createVisibility());
            case JOIN_ROOM -> {
                if (form.canSubmitCode()) {
                    session.requestJoinRoom(form.codeInput());
                }
            }
            case PUBLIC_LIST -> {
                if (form.canJoinSelected()) {
                    session.requestJoinRoom(form.selectedRoom().code());
                }
            }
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

    // ------------------------------------------------------------------
    // InputProcessor
    // ------------------------------------------------------------------

    @Override
    public boolean keyDown(int keycode) {
        session.clearError(); // un error viejo no debe quedar pintado al navegar
        switch (keycode) {
            case Input.Keys.ESCAPE -> {
                Gdx.app.exit();
                return true;
            }
            case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER, Input.Keys.J -> {
                activate();
                return true;
            }
            case Input.Keys.UP -> {
                if (form.field() == RoomMenuForm.Field.PUBLIC_LIST) {
                    form.moveListCursor(-1);
                } else {
                    form.moveField(-1);
                }
                return true;
            }
            case Input.Keys.DOWN, Input.Keys.TAB -> {
                if (form.field() == RoomMenuForm.Field.PUBLIC_LIST) {
                    form.moveListCursor(1);
                } else {
                    form.moveField(1);
                }
                return true;
            }
            case Input.Keys.LEFT -> {
                if (form.field() == RoomMenuForm.Field.PUBLIC_LIST) {
                    form.moveListCursor(-1);
                } else {
                    form.moveField(-1);
                }
                return true;
            }
            case Input.Keys.RIGHT -> {
                if (form.field() == RoomMenuForm.Field.PUBLIC_LIST) {
                    form.moveListCursor(1);
                } else {
                    form.moveField(1);
                }
                return true;
            }
            case Input.Keys.P -> {
                form.toggleCreateVisibility();
                return true;
            }
            case Input.Keys.BACKSPACE -> {
                if (form.field() == RoomMenuForm.Field.JOIN_ROOM) {
                    form.backspaceCode();
                }
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    @Override
    public boolean keyTyped(char character) {
        if (form.field() == RoomMenuForm.Field.JOIN_ROOM
                && character >= 32 && character < 127) {
            session.clearError();
            form.typeCodeChar(character);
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
    RoomMenuForm form() {
        return form;
    }
}