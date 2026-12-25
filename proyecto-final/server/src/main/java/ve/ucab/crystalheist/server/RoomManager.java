package ve.ucab.crystalheist.server;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import ve.ucab.crystalheist.net.ErrorCode;
import ve.ucab.crystalheist.net.ErrorMsg;
import ve.ucab.crystalheist.map.MapGenerator;
import ve.ucab.crystalheist.map.RuleBasedMapGenerator;
import ve.ucab.crystalheist.net.AbilityIntent;
import ve.ucab.crystalheist.net.ChooseClass;
import ve.ucab.crystalheist.net.ConfigureMatch;
import ve.ucab.crystalheist.net.Leave;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.MoveIntent;
import ve.ucab.crystalheist.net.ReadyToggle;
import ve.ucab.crystalheist.net.ShootIntent;
import ve.ucab.crystalheist.util.Clock;

/**
 * Gestor del servidor (F2: sala única pre-creada, decisiones 9 y 10):
 * registra las conexiones (topes totales y por IP), convierte los mensajes
 * de red en {@link RoomCommand} para la inbox de la sala y re-abre la sala
 * cuando se cierra por estar vacía, conservando el código (decisión 9).
 *
 * <p>No contiene estado de juego: la sala es la única dueña de su mundo.
 * Este gestor solo enruta y cuenta conexiones ({@link ConcurrentHashMap}),
 * sin candados propios.</p>
 */
public final class RoomManager {

    /** Alfabeto del código de sala (sin I ni O para no confundirlos con 1 y 0). */
    static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ";

    private final ServerConfig config;
    private final Clock clock;
    private final AtomicReference<Room> room = new AtomicReference<>();
    private final Map<Integer, ClientSession> sessions = new ConcurrentHashMap<>();
    private final Map<Integer, String> names = new ConcurrentHashMap<>();
    private final Map<String, Integer> connectionsPerIp = new ConcurrentHashMap<>();
    private final AtomicInteger nextClientId = new AtomicInteger(1);
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);
    private final String roomCode;
    private final MapGenerator mapGenerator;
    private final Random seedRandom;

    RoomManager(ServerConfig config, Clock clock, String roomCode) {
        this(config, clock, roomCode, RuleBasedMapGenerator.standard(), new Random(0L));
    }

    /**
     * Construye el gestor con generador de mapas y fuente de semillas
     * inyectados (regla 4 de {@code AGENTS.md}: aleatoriedad con
     * {@code Random} inyectado; los tests usan {@code FixedMapGenerator}
     * para geometría conocida).
     *
     * @param mapGenerator generador de mapas de cada partida
     * @param seedRandom aleatorio del que la sala saca la semilla del mapa
     */
    RoomManager(ServerConfig config, Clock clock, String roomCode,
            MapGenerator mapGenerator, Random seedRandom) {
        this.config = config;
        this.clock = clock;
        this.roomCode = roomCode;
        this.mapGenerator = mapGenerator;
        this.seedRandom = seedRandom;
        Room initial = new Room(roomCode, config, clock, this, mapGenerator, seedRandom);
        room.set(initial);
        initial.start();
    }

    /** @return el código de la sala (constante durante la vida del servidor). */
    public String roomCode() {
        return roomCode;
    }

    /** Asigna el siguiente id de cliente (único y creciente). */
    public int nextClientId() {
        return nextClientId.getAndIncrement();
    }

    /**
     * Registra una conexión contra los topes del enunciado (doc 10):
     * máximo total y máximo por IP.
     *
     * @return false si se superó un tope (la conexión recibirá
     *         {@code SERVIDOR_LLENO} y se cierra)
     */
    public boolean tryRegister(ClientSession session) {
        if (sessions.size() >= config.maxTotalConnections()) {
            return false;
        }
        int sameIp = connectionsPerIp.getOrDefault(session.remoteAddress(), 0);
        if (sameIp >= config.maxConnectionsPerIp()) {
            return false;
        }
        sessions.put(session.id(), session);
        connectionsPerIp.merge(session.remoteAddress(), 1, Integer::sum);
        return true;
    }

    /**
     * El cliente pasó el {@code Hello}: se inscribe en la sala.
     * (El id ya se envió en el {@code HelloAccepted} que emitió la sesión.)
     */
    public void helloAccepted(int id, String name) {
        if (shuttingDown.get()) {
            return;
        }
        names.put(id, name);
        Room current = room.get();
        if (current != null) {
            current.submit(new RoomCommand.Join(id, name));
        }
    }

    /**
     * Convierte un mensaje de un cliente ya inscrito en su comando de sala
     * y lo mete en la inbox (los hilos de red no tocan la sala en directo).
     */
    public void dispatch(int id, Message message) {
        if (shuttingDown.get()) {
            return;
        }
        if (message instanceof ChooseClass choose) {
            room.get().submit(new RoomCommand.ChooseClassMsg(id, choose.heroClass()));
        } else if (message instanceof ReadyToggle ready) {
            room.get().submit(new RoomCommand.ReadyToggleMsg(id, ready.ready()));
        } else if (message instanceof ConfigureMatch configure) {
            room.get().submit(new RoomCommand.ConfigureMatchMsg(id, configure.mapStyle(), configure.mode()));
        } else if (message instanceof MoveIntent move) {
            room.get().submit(new RoomCommand.MoveMsg(id, move.mask()));
        } else if (message instanceof ShootIntent shoot) {
            room.get().submit(new RoomCommand.ShootMsg(id, shoot.direction()));
        } else if (message instanceof AbilityIntent) {
            // La dirección del mensaje se ignora (el mundo resuelve la
            // habilidad por la mirada del héroe, F1): solo importa el id.
            room.get().submit(new RoomCommand.AbilityMsg(id));
        } else if (message instanceof Leave) {
            room.get().submit(new RoomCommand.LeaveMsg(id));
        }
        // Ping: el lector de la sesión ya lo respondió con Pong; no es comando de sala.
    }

    /**
     * El cliente se fue (cierre del socket, error de protocolo). Idempotente:
     * la sesión lo llama una sola vez.
     */
    public void clientLeft(int id) {
        ClientSession gone = sessions.remove(id);
        if (gone == null) {
            return;
        }
        connectionsPerIp.merge(gone.remoteAddress(), -1, Integer::sum);
        names.remove(id);
        if (shuttingDown.get()) {
            return;
        }
        Room current = room.get();
        if (current != null) {
            current.submit(new RoomCommand.Disconnect(id));
        }
    }

    /** Envía un mensaje a una conexión (no-op si ya se fue). */
    public void sendTo(int id, Message message) {
        ClientSession session = sessions.get(id);
        if (session != null) {
            session.send(message);
        }
    }

    /** @return el nombre validado en el {@code Hello} (o {@code "?"}). */
    public String nameOf(int id) {
        return names.getOrDefault(id, "?");
    }

    /**
     * La sala se cerró por estar vacía: se re-abre una sala nueva con el
     * <b>mismo código</b> (decisión 9: el código sobrevive al cierre).
     */
    public void roomClosed(String code) {
        if (shuttingDown.get()) {
            return;
        }
        Room old = room.get();
        Room fresh = new Room(code, config, clock, this, mapGenerator, seedRandom);
        if (room.compareAndSet(old, fresh)) {
            fresh.start();
            old.stop();
        }
    }

    /**
     * Genera un código de sala de 4 letras (alfabeto sin I ni O).
     *
     * @param random aleatorio con semilla inyectada (determinismo, regla 4)
     */
    public static String generateRoomCode(java.util.Random random) {
        StringBuilder sb = new StringBuilder(4);
        for (int i = 0; i < 4; i++) {
            sb.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
        }
        return sb.toString();
    }

    /** @return la sala actual (la usan los tests). */
    public Room currentRoom() {
        return room.get();
    }

    /** @return cuántas conexiones vivas hay. */
    public int liveConnections() {
        return sessions.size();
    }

    /**
     * @return cuántos jugadores hay conectados al servidor (lo muestra el
     *         menú LAN al alojar, doc 13 §4.2)
     */
    public int playersConnected() {
        return sessions.size();
    }

    /**
     * Apaga el gestor (lo llama {@link GameServer#stop()}): detiene la sala,
     * avisa a cada conexión con {@code ErrorMsg(SERVIDOR_CERRADO)} y cierra
     * su sesión para que los clientes vuelvan al menú con un mensaje claro
     * (doc 13 §4.2, regla 5). Idempotente.
     */
    public void shutdown() {
        if (!shuttingDown.compareAndSet(false, true)) {
            return;
        }
        Room current = room.get();
        if (current != null) {
            current.stop();
        }
        // Orden determinista de cierre (id de cliente creciente) en vez de
        // recorrer el ConcurrentHashMap (regla 4 de AGENTS.md).
        Map<Integer, ClientSession> ordered = new TreeMap<>(Comparator.naturalOrder());
        ordered.putAll(sessions);
        for (ClientSession session : new ArrayList<>(ordered.values())) {
            session.send(new ErrorMsg(ErrorCode.SERVIDOR_CERRADO));
            session.close();
        }
        sessions.clear();
        connectionsPerIp.clear();
        names.clear();
    }

    /** @return la configuración (la usan los tests). */
    public ServerConfig config() {
        return config;
    }

    /** @return el reloj inyectado (lo usan los tests). */
    public Clock clock() {
        return clock;
    }
}
