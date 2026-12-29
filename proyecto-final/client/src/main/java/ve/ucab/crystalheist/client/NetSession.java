package ve.ucab.crystalheist.client;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.LongSupplier;
import ve.ucab.crystalheist.net.ConnectionTarget;
import ve.ucab.crystalheist.net.CreateRoom;
import ve.ucab.crystalheist.net.ErrorCode;
import ve.ucab.crystalheist.net.ErrorMsg;
import ve.ucab.crystalheist.net.EventKind;
import ve.ucab.crystalheist.net.GameEventMsg;
import ve.ucab.crystalheist.net.Hello;
import ve.ucab.crystalheist.net.HelloAccepted;
import ve.ucab.crystalheist.net.JoinRoom;
import ve.ucab.crystalheist.net.Leave;
import ve.ucab.crystalheist.net.ListRooms;
import ve.ucab.crystalheist.net.MatchEnd;
import ve.ucab.crystalheist.net.MatchStart;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.Protocol;
import ve.ucab.crystalheist.net.ProtocolException;
import ve.ucab.crystalheist.net.Pong;
import ve.ucab.crystalheist.net.QuickPlay;
import ve.ucab.crystalheist.net.Rematch;
import ve.ucab.crystalheist.net.RoomInfo;
import ve.ucab.crystalheist.net.RoomJoined;
import ve.ucab.crystalheist.net.RoomList;
import ve.ucab.crystalheist.net.RoomState;
import ve.ucab.crystalheist.net.RoomUpdate;
import ve.ucab.crystalheist.net.RoomVisibility;
import ve.ucab.crystalheist.net.Snapshot;

/**
 * Sesión de red del cliente (docs/PROMPT-F2.md, fase 3): máquina de
 * estados {@code CONNECTING → ROOM_MENU → LOBBY → COUNTDOWN → MATCH →
 * GAME_OVER → DISCONNECTED}. El {@code ROOM_MENU} (F3 fase 7) aparece en
 * servidores multi-sala tras el {@code HelloAccepted}; en el de sala única
 * (LAN) el {@code RoomJoined} llega en el mismo burst y se salta.
 *
 * <p><b>Hilos</b> (regla 2 de {@code AGENTS.md}): un solo hilo (el lector)
 * toca el socket y publica el estado; el hilo de render solo <i>lee</i>
 * (accesores {@code volatile} / cola concurrente / buffer con su propio
 * lock) y <i>escribe</i> a través de {@link #send} (una sola puerta de
 * entrada, el write del {@link ClientSocket} es atómico). El estado lo
 * cambia únicamente el hilo lector, salvo el cierre y {@link #leaveRoom()},
 * que son idempotentes.</p>
 *
 * <p>Flujo esperado (doc 04 §6): {@code Hello} → {@code HelloAccepted} →
 * (multi-sala: elección de sala con {@code QuickPlay} / {@code CreateRoom} /
 * {@code JoinRoom} / {@code ListRooms}) → {@code RoomJoined} +
 * {@code RoomUpdate} (LOBBY) → {@code RoomUpdate} con COUNTDOWN (COUNTDOWN)
 * → {@code MatchStart} (MATCH) → {@code Snapshot} a 20 Hz +
 * {@code GameEventMsg} → {@code MatchEnd} (GAME_OVER). Un {@code ErrorMsg}
 * deja el mensaje para la pantalla (si el servidor cierra la conexión tras
 * versión/clave, el lector pasa a DISCONNECTED con el mensaje intacto).</p>
 */
public final class NetSession implements AutoCloseable {

    /** Tope para establecer la conexión TCP. */
    public static final int CONNECT_TIMEOUT_MILLIS = 5000;

    /** Estado de la sesión, según el mensaje recibido (doc 04 §6). */
    public enum State {
        /** Conectando / esperando el {@code HelloAccepted}. */
        CONNECTING,
        /**
         * Menú de salas (F3 fase 7, doc 15 §3): tras el {@code HelloAccepted}
         * en un servidor multi-sala el cliente elige sala con
         * {@code QuickPlay} / {@code CreateRoom} / {@code JoinRoom} /
         * {@code ListRooms}. En el servidor de sala única (LAN) el
         * {@code RoomJoined} llega en el mismo burst y este estado nunca se
         * dibuja (salvo que la sala esté llena: entonces se espera aquí).
         */
        ROOM_MENU,
        /** En el lobby (recién entrado o sala abierta). */
        LOBBY,
        /** Cuenta regresiva del servidor antes de la partida. */
        COUNTDOWN,
        /** Partida en curso (recibido el {@code MatchStart}). */
        MATCH,
        /**
         * Partida terminada (recibido el {@code MatchEnd}, F3 fase 5): el
         * cliente muestra la pantalla de ganador. Es pegajoso: el
         * {@code RoomUpdate(OPEN)} de la sala que reabre no lo pisa hasta
         * que el jugador la descarta ({@link #dismissGameOver()}).
         */
        GAME_OVER,
        /** Canal cerrado (ordenadamente o por error). */
        DISCONNECTED
    }

    /**
     * Fábrica de canales: permite probar la máquina de estados con un
     * {@link NetConnection} falso y en producción usar
     * {@link ClientSocket#connect}.
     */
    @FunctionalInterface
    public interface ConnectionFactory {

        /**
         * @return el canal abierto
         * @throws IOException si no se pudo conectar
         */
        NetConnection create() throws IOException;
    }

    private final ConnectionFactory factory;
    private final String host;
    private final int port;
    private final String name;
    private final String password;
    private final LongSupplier clock;
    private final ConcurrentLinkedQueue<GameEventMsg> events = new ConcurrentLinkedQueue<>();
    private final SnapshotBuffer snapshotBuffer = new SnapshotBuffer();
    private final Thread readerThread;
    private final Object closeLock = new Object();

    private volatile NetConnection connection;
    private volatile State state = State.CONNECTING;
    private volatile boolean closed;
    private volatile int localId = -1;
    /** F4 fase 5 (V6, doc 16 §2): el servidor arrancó con {@code --dev}. */
    private volatile boolean devMode;
    private volatile int slot = -1;
    private volatile String roomCode = "";
    private volatile RoomUpdate roomUpdate;
    /** Última lista de salas públicas recibida (F3 fase 7; la pide el menú). */
    private volatile List<RoomInfo> roomList = List.of();
    private volatile MatchStart matchStart;
    private volatile MatchEnd matchEnd;
    /**
     * Premios de cierre (F4 M8, doc 16 §M8): el evento {@code
     * AWARDS_COMPUTED} llega justo antes del {@code MatchEnd} (mismo
     * broadcaster, orden TCP). Se guarda aquí —no solo en la cola de
     * eventos— porque la vista pasa a {@code GAME_OVER} antes de drenarlos
     * y la pantalla de fin los necesita.
     */
    private volatile List<GameEventMsg.Award> awards = List.of();
    private volatile long pingMillis = -1;
    private volatile String errorMessage;

    /**
     * @param factory crea el canal de red (en tests: un canal falso)
     * @param host nombre del servidor (solo para mensajes de error)
     * @param port puerto del servidor (solo para mensajes de error)
     * @param name nombre visible del jugador
     * @param password clave del servidor (vacía si no la exige)
     * @param clock reloj en ms (llegadas de snapshot y medición de ping)
     */
    public NetSession(ConnectionFactory factory, String host, int port, String name,
            String password, LongSupplier clock) {
        this.factory = factory;
        this.host = host;
        this.port = port;
        this.name = name;
        this.password = password;
        this.clock = clock;
        this.readerThread = new Thread(this::runReader, "net-session-" + name);
        this.readerThread.setDaemon(true);
        this.readerThread.start();
    }

    /**
     * Abre una sesión contra un servidor real (con {@code Ping} cada 2 s).
     *
     * @param host nombre o IP del servidor
     * @param port puerto TCP
     * @param name nombre visible del jugador
     * @param password clave del servidor (vacía si no la exige)
     * @return la sesión, ya conectando (si falla, pasa a DISCONNECTED con
     *         mensaje claro)
     */
    public static NetSession connect(String host, int port, String name, String password) {
        return connect(host, port, name, password, 0L);
    }

    /**
     * Abre una sesión contra un servidor real, con latencia simulada
     * opcional ({@code --lag}, tarea 2.9): si {@code lagMillis > 0}, el
     * canal real se envuelve en un {@link LaggySocket}.
     *
     * @param host nombre o IP del servidor
     * @param port puerto TCP
     * @param name nombre visible del jugador
     * @param password clave del servidor (vacía si no la exige)
     * @param lagMillis latencia simulada de ida y vuelta en ms (0 = sin lag)
     * @return la sesión, ya conectando
     */
    public static NetSession connect(String host, int port, String name, String password,
            long lagMillis) {
        ConnectionTarget target = isLocalHost(host)
                ? ConnectionTarget.local(port)
                : ConnectionTarget.other(host, port);
        return connect(target, name, password, lagMillis);
    }

    /**
     * Abre una sesión contra el destino elegido en el menú Online/LAN: el
     * cliente de red no sabe si habla con el VPS o con la laptop de un
     * anfitrión (doc 13 §1).
     *
     * @param target destino de la conexión (modo, host y puerto)
     * @param name nombre visible del jugador
     * @param password clave del servidor (vacía si no la exige)
     * @param lagMillis latencia simulada de ida y vuelta en ms (0 = sin lag)
     * @return la sesión, ya conectando
     */
    public static NetSession connect(ConnectionTarget target, String name, String password,
            long lagMillis) {
        ConnectionFactory real = () ->
                ClientSocket.connect(target.host(), target.port(), CONNECT_TIMEOUT_MILLIS);
        ConnectionFactory factory;
        if (lagMillis > 0) {
            factory = () -> {
                ClientSocket socket = ClientSocket.connect(target.host(), target.port(),
                        CONNECT_TIMEOUT_MILLIS);
                LaggySocket laggy = LaggySocket.wrap(socket, lagMillis,
                        new Random(lagMillis * 7919L + 17L));
                socket.routePingsThrough(laggy);
                return laggy;
            };
        } else {
            factory = real;
        }
        return new NetSession(factory, target.host(), target.port(), name, password,
                System::currentTimeMillis);
    }

    private static boolean isLocalHost(String host) {
        return ConnectionTarget.LOCAL_HOST.equalsIgnoreCase(host) || "127.0.0.1".equals(host);
    }

    /**
     * @return un {@link NetConnection} falso con cola en memoria (tests).
     */
    public static ConnectionFactory factoryOf(NetConnection connection) {
        return () -> connection;
    }

    private void runReader() {
        NetConnection conn;
        try {
            conn = factory.create();
        } catch (IOException e) {
            setDisconnected("No se pudo conectar a " + host + ":" + port);
            return;
        }
        this.connection = conn;
        try {
            conn.write(new Hello(Protocol.VERSION, name, password));
            while (true) {
                Message message = conn.read();
                if (message == null) {
                    setDisconnected("Desconectado del servidor");
                    return;
                }
                handle(message);
            }
        } catch (IOException e) {
            setDisconnected("Desconectado del servidor");
        } catch (ProtocolException e) {
            setDisconnected("Error de protocolo: " + e.getMessage());
        }
    }

    private void handle(Message message) {
        switch (message) {
            case HelloAccepted h -> {
                localId = h.yourId();
                devMode = h.devMode();
                // F3 fase 7: en un servidor multi-sala el cliente queda en el
                // menú de salas y elige dónde entrar; en sala única (LAN) el
                // RoomJoined llega en el mismo burst y LOBBY pisa a
                // ROOM_MENU casi al instante (nunca se dibuja).
                transition(State.ROOM_MENU);
            }
            case RoomJoined r -> {
                slot = r.slot();
                roomCode = r.code();
                transition(State.LOBBY);
            }
            case RoomList l -> roomList = l.rooms();
            case RoomUpdate u -> {
                roomUpdate = u;
                if (u.state() == RoomState.COUNTDOWN) {
                    transition(State.COUNTDOWN);
                } else if (u.state() == RoomState.OPEN) {
                    // F3 fase 5: el MatchEnd y el RoomUpdate(OPEN) de la sala
                    // que reabre llegan juntos (orden TCP). La pantalla de
                    // ganador es pegajosa: no se pisa hasta que el jugador la
                    // descarta con dismissGameOver().
                    // F3 fase 7: guarda contra un RoomUpdate rancio — tras
                    // leaveRoom() el roomCode queda vacío y este broadcast
                    // (de la sala que ya no es) no resucita el lobby.
                    if (state != State.GAME_OVER && !roomCode.isEmpty()) {
                        transition(State.LOBBY);
                    }
                }
            }
            case MatchStart m -> {
                matchStart = m;
                // F4 M8: los premios de la partida anterior se descartan —
                // si esta los trae apagados, la pantalla de fin no debe
                // pintar títulos rancios.
                awards = List.of();
                transition(State.MATCH);
            }
            case Snapshot s -> snapshotBuffer.add(s, clock.getAsLong());
            case GameEventMsg e -> {
                events.add(e);
                // F4 M8: los premios se guardan aparte — la pantalla de fin
                // los lee de aquí (la cola de eventos se drena en MATCH y
                // este evento puede llegar justo antes del GAME_OVER).
                if (e.kind() == EventKind.AWARDS_COMPUTED && e.awards() != null) {
                    awards = e.awards();
                }
            }
            case Pong p -> pingMillis = clock.getAsLong() - p.timestamp();
            case MatchEnd me -> {
                // F3 fase 5 (RF-21): el servidor decidió el final; el cliente
                // solo lo muestra. El estado GAME_OVER es pegajoso (ver
                // RoomUpdate OPEN arriba).
                matchEnd = me;
                transition(State.GAME_OVER);
            }
            case ErrorMsg err -> errorMessage = describeError(err.code());
            default -> {
                // Ping y Leave no vienen del servidor en F2
            }
        }
    }

    private void transition(State next) {
        State current = state;
        if (current == State.DISCONNECTED || current == next) {
            return;
        }
        // CONNECTING→ROOM_MENU→LOBBY→COUNTDOWN→MATCH→GAME_OVER; la sala
        // reabierta vuelve a LOBBY (y GAME_OVER solo se descarta a mano,
        // F3 fase 5). F3 fase 7: leaveRoom() devuelve a ROOM_MENU desde
        // LOBBY o GAME_OVER, y el RoomJoined del servidor de sala única
        // pasa de ROOM_MENU a LOBBY.
        boolean legal = switch (next) {
            case ROOM_MENU -> current == State.CONNECTING || current == State.LOBBY
                    || current == State.GAME_OVER;
            case LOBBY -> current == State.ROOM_MENU || current == State.GAME_OVER
                    || current == State.CONNECTING;
            case COUNTDOWN -> current == State.LOBBY;
            case MATCH -> current == State.COUNTDOWN || current == State.LOBBY;
            case GAME_OVER -> current == State.MATCH;
            default -> false;
        };
        if (legal) {
            state = next;
        }
    }

    /**
     * Descarta la pantalla de ganador y vuelve al lobby (F3 fase 5): lo
     * llama el cliente al pulsar ENTER/ESC/SPACE en {@code GAME_OVER}. Sin
     * esto el estado sería pegajoso para siempre y el jugador no podría
     * volver a jugar sin reconectar.
     */
    public void dismissGameOver() {
        transition(State.LOBBY);
    }

    /**
     * Sale de la sala actual y vuelve al menú de salas (F3 fase 7): lo llama
     * {@code OnlineView} al pulsar ESC en el lobby o «Salir» en la pantalla
     * de fin. Escribe el estado desde el hilo de render —es idempotente y
     * seguro—: {@code state} es {@code volatile} y el servidor procesa el
     * {@code Leave} en orden con el resto de comandos de la sala.
     *
     * <p>Tras el {@code Leave} el servidor difunde un {@code RoomUpdate} de
     * la sala (puesto liberado); aquí {@code roomCode} queda vacío, así que
     * la guarda del {@code RoomUpdate(OPEN)} evita que ese broadcast rancio
     * resucite el lobby.</p>
     */
    public void leaveRoom() {
        send(Leave.INSTANCE);
        slot = -1;
        roomCode = "";
        roomUpdate = null;
        transition(State.ROOM_MENU);
    }

    /** Partida rápida (F3 fase 7): el servidor ubica o crea una sala pública. */
    public void requestQuickPlay() {
        send(QuickPlay.INSTANCE);
    }

    /**
     * Crea una sala pública o privada (F3 fase 7). El creador es el
     * anfitrión (el primero en llegar).
     *
     * @param visibility pública (sale en la lista) o privada (solo con código)
     */
    public void requestCreateRoom(RoomVisibility visibility) {
        send(new CreateRoom(visibility));
    }

    /**
     * Se une a una sala con su código de 4 letras (F3 fase 7). El servidor lo
     * normaliza (mayúsculas y sin espacios).
     *
     * @param code código tal cual lo escribió el jugador
     */
    public void requestJoinRoom(String code) {
        send(new JoinRoom(code));
    }

    /** Pide la lista de salas públicas (F3 fase 7; la respuesta es {@code RoomList}). */
    public void requestListRooms() {
        send(ListRooms.INSTANCE);
    }

    /**
     * Pide revancha (F3 fase 7): el jugador vuelve al lobby ya listo; cuando
     * los tres la piden, la sala arranca la cuenta con un mapa nuevo.
     */
    public void requestRematch() {
        send(Rematch.INSTANCE);
    }

    /**
     * Borra el mensaje de error pendiente (F3 fase 7): lo llama el menú de
     * salas al navegar o confirmar, para que un error viejo (p. ej. «La sala
     * no existe») no quede pintado mientras el jugador elige otra opción.
     */
    public void clearError() {
        errorMessage = null;
    }

    private void setDisconnected(String message) {
        if (state != State.DISCONNECTED) {
            state = State.DISCONNECTED;
            if (errorMessage == null) {
                errorMessage = message;
            }
        }
    }

    /**
     * Envía un mensaje al servidor (lo llama el hilo de render; es la única
     * puerta de escritura junto con el hilo de ping del
     * {@link ClientSocket}).
     */
    public void send(Message message) {
        NetConnection conn = connection;
        if (conn == null || closed) {
            return;
        }
        try {
            conn.write(message);
        } catch (IOException e) {
            setDisconnected("Desconectado del servidor");
        }
    }

    /** Cierra la sesión (idempotente): avisa con {@code Leave} y corta el canal. */
    @Override
    public void close() {
        synchronized (closeLock) {
            if (closed) {
                return;
            }
            closed = true;
            setDisconnected("Desconectado");
            NetConnection conn = connection;
            if (conn != null) {
                try {
                    conn.write(Leave.INSTANCE);
                } catch (IOException e) {
                    // el canal ya estaba muerto
                }
                conn.close();
            }
            readerThread.interrupt();
        }
    }

    /** Texto claro (para la pantalla) de cada código de error. */
    static String describeError(ErrorCode code) {
        return switch (code) {
            case VERSION_INCOMPATIBLE -> "El servidor usa otra versión del juego";
            case CLAVE_INCORRECTA -> "Clave incorrecta";
            case NOMBRE_INVALIDO -> "Nombre inválido (1-16 letras, números, espacio, _ o -)";
            case SERVIDOR_LLENO -> "El servidor está lleno";
            case NO_ERES_ANFITRION -> "Solo el anfitrión puede cambiar las opciones de la partida";
            case DEMASIADAS_SOLICITUDES -> "Mensajes demasiado frecuentes, espera un momento";
            case SALA_EN_PARTIDA -> "La sala ya está en partida";
            case SALA_LLENA -> "La sala está llena; espera a que se libre un puesto";
            case SALA_NO_EXISTE -> "La sala no existe";
            case SERVIDOR_CERRADO -> "El anfitrión cerró la partida";
        };
    }

    // ------------------------------------------------------------------
    // Lecturas para el hilo de render
    // ------------------------------------------------------------------

    /** @return el estado actual de la máquina. */
    public State state() {
        return state;
    }

    /** @return true si la sesión fue cerrada. */
    public boolean isClosed() {
        return closed;
    }

    /** @return id asignado por el servidor (o −1 si aún no). */
    public int localId() {
        return localId;
    }

    /**
     * @return {@code true} si el servidor arrancó con {@code --dev} (F4
     *         fase 5, doc 16 §2): el anfitrión ve el panel de interruptores
     *         M1-M9 en el lobby; sin él solo se ven mutador y estilo.
     */
    public boolean devMode() {
        return devMode;
    }

    /** @return slot del jugador en la sala (0-2, o −1 si aún no). */
    public int slot() {
        return slot;
    }

    /** @return código de la sala (o cadena vacía si aún no). */
    public String roomCode() {
        return roomCode;
    }

    /** @return el último estado de lobby recibido, o {@code null}. */
    public RoomUpdate latestRoomUpdate() {
        return roomUpdate;
    }

    /**
     * @return la última lista de salas públicas recibida (F3 fase 7), o una
     *         lista vacía si aún no llegó ninguna (el menú la pide al abrir).
     *         Devuelve una copia inmutable defensiva: la lista es pequeña
     *         (≤ {@code maxRooms} filas) y el menú la lee cada fotograma.
     */
    public List<RoomInfo> latestRoomList() {
        return List.copyOf(roomList);
    }

    /** @return el {@code MatchStart} recibido, o {@code null}. */
    public MatchStart matchStart() {
        return matchStart;
    }

    /** @return el {@code MatchEnd} recibido (F3), o {@code null}. */
    public MatchEnd matchEnd() {
        return matchEnd;
    }

    /**
     * Premios de cierre recibidos (F4 M8, doc 16 §M8): el {@code
     * AWARDS_COMPUTED} que el servidor difundió justo antes del {@code
     * MatchEnd}. La pantalla de fin pinta el título de cada jugador con
     * {@link ve.ucab.crystalheist.rules.AwardTitle#fromCode(int)}.
     *
     * @return premios (lista vacía si la partida no los envió: interruptor
     *         {@code awards} apagado o servidor anterior)
     */
    public List<GameEventMsg.Award> awards() {
        // Copia defensiva: el campo es un List mutable y la vista solo lo
        // lee (SpotBugs EI_EXPOSE_REP); se llama una vez por pantalla.
        return List.copyOf(awards);
    }

    /** @return buffer de snapshots para la interpolación. */
    public SnapshotBuffer snapshotBuffer() {
        return snapshotBuffer;
    }

    /**
     * Devuelve y vacía los eventos de juego recibidos desde el último
     * drenado (SFX y efectos).
     */
    public List<GameEventMsg> drainEvents() {
        List<GameEventMsg> drained = new ArrayList<>();
        GameEventMsg event;
        while ((event = events.poll()) != null) {
            drained.add(event);
        }
        return drained;
    }

    /** @return latencia última medida en ms (o −1 si aún no hay). */
    public long pingMillis() {
        return pingMillis;
    }

    /** @return mensaje de error para la pantalla, o {@code null}. */
    public String errorMessage() {
        return errorMessage;
    }
}
