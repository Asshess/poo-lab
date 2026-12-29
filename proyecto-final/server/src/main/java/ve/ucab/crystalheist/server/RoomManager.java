package ve.ucab.crystalheist.server;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;
import ve.ucab.crystalheist.net.ErrorCode;
import ve.ucab.crystalheist.net.ErrorMsg;
import ve.ucab.crystalheist.map.MapGenerator;
import ve.ucab.crystalheist.map.RuleBasedMapGenerator;
import ve.ucab.crystalheist.net.AbilityIntent;
import ve.ucab.crystalheist.net.ChooseClass;
import ve.ucab.crystalheist.net.ConfigureMatch;
import ve.ucab.crystalheist.net.DashIntent;
import ve.ucab.crystalheist.net.SetMatchOptions;
import ve.ucab.crystalheist.net.CreateRoom;
import ve.ucab.crystalheist.net.JoinRoom;
import ve.ucab.crystalheist.net.Leave;
import ve.ucab.crystalheist.net.ListRooms;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.MoveIntent;
import ve.ucab.crystalheist.net.QuickPlay;
import ve.ucab.crystalheist.net.ReadyToggle;
import ve.ucab.crystalheist.net.Rematch;
import ve.ucab.crystalheist.net.RoomInfo;
import ve.ucab.crystalheist.net.RoomList;
import ve.ucab.crystalheist.net.RoomState;
import ve.ucab.crystalheist.net.RoomVisibility;
import ve.ucab.crystalheist.net.ShootIntent;
import ve.ucab.crystalheist.util.Clock;

/**
 * Gestor de salas del servidor (docs 04 §3 y 15 §5). Tiene dos
 * configuraciones de una misma implementación (decisión 9 de F2 y F3 fase
 * 7):
 *
 * <ul>
 *   <li><b>sala única</b> ({@code maxRooms == 1}, el servidor LAN/embebido):
 *       una sala pre-creada al arrancar; el cliente entra automáticamente al
 *       pasar el {@code Hello} (no hay menú de salas, doc 15 §5); al vaciarse
 *       se cierra y se re-abre <b>conservando el código</b> (decisión 9). Es
 *       el comportamiento de F2, intacto.</li>
 *   <li><b>multi-sala</b> ({@code maxRooms > 1}, el servidor online): el
 *       cliente elige sala con {@code QuickPlay} / {@code CreateRoom} /
 *       {@code JoinRoom} / {@code ListRooms} (F3 fase 7); cada sala vive en
 *       su propio hilo y se retira del registro al cerrarse (el código queda
 *       libre).</li>
 * </ul>
 *
 * <p>No contiene estado de juego: cada sala es la única dueña de su mundo.
 * Este gestor enruta (mapas {@link ConcurrentHashMap}, sin candados propios)
 * y aplica los topes del doc 15 §7: conexiones totales y por IP, y una
 * creación de sala cada {@code roomCreateCooldownMillis} por conexión. La
 * creación de salas usa <b>un solo candado</b> ({@link #roomLock}, doc 15
 * §5) para que dos hilos no superen {@code maxRooms} ni compartan código; la
 * carrera por el último puesto de una sala la resuelve el hilo de la sala
 * (procesa los {@code Join} de su inbox en orden: el primero se sienta, los
 * demás esperan con {@code SALA_LLENA}).</p>
 */
public final class RoomManager {

    private static final Logger LOG = Logger.getLogger(RoomManager.class.getName());

    /** Alfabeto del código de sala (sin I ni O para no confundirlos con 1 y 0). */
    static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ";

    private final ServerConfig config;
    private final Clock clock;
    private final boolean singleRoom;
    private final AtomicReference<Room> room = new AtomicReference<>();
    private final Map<String, Room> rooms = new ConcurrentHashMap<>();
    private final Map<Integer, Room> roomOfClient = new ConcurrentHashMap<>();
    private final Map<Integer, Long> lastRoomCreateMillis = new ConcurrentHashMap<>();
    private final Object roomLock = new Object();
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
     * <p>En modo sala única ({@code config.maxRooms() == 1}) crea y arranca
     * la sala inicial con {@code roomCode}; en modo multi-sala ignora el
     * código (las salas se crean bajo demanda con {@link #newCode}).</p>
     *
     * @param mapGenerator generador de mapas de cada partida
     * @param seedRandom aleatorio del que las salas sacan la semilla del mapa
     */
    RoomManager(ServerConfig config, Clock clock, String roomCode,
            MapGenerator mapGenerator, Random seedRandom) {
        this.config = config;
        this.clock = clock;
        this.singleRoom = config.maxRooms() == 1;
        this.roomCode = this.singleRoom ? roomCode : null;
        this.mapGenerator = mapGenerator;
        this.seedRandom = seedRandom;
        if (this.singleRoom) {
            Room initial = new Room(roomCode, config, clock, this, mapGenerator, seedRandom);
            room.set(initial);
            initial.start();
        }
    }

    /**
     * @return el código de la sala única (constante durante la vida del
     *         servidor en modo LAN) o {@code null} en modo multi-sala (las
     *         salas llevan código propio; {@link GameServer#roomCode()})
     */
    public String roomCode() {
        return roomCode;
    }

    /** @return true si el gestor trabaja en modo sala única (maxRooms == 1). */
    public boolean isSingleRoom() {
        return singleRoom;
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
     * El cliente pasó el {@code Hello}: en modo sala única se inscribe en la
     * sala pre-creada (F2: entrada automática, doc 15 §5); en modo multi-sala
     * solo se registra el nombre — el cliente elegirá sala con
     * {@code QuickPlay}, {@code CreateRoom}, {@code JoinRoom} o
     * {@code ListRooms} (F3 fase 7). (El id ya se envió en el
     * {@code HelloAccepted} que emitió la sesión.)
     */
    public void helloAccepted(int id, String name) {
        if (shuttingDown.get()) {
            return;
        }
        names.put(id, name);
        if (singleRoom) {
            Room current = room.get();
            if (current != null) {
                current.submit(new RoomCommand.Join(id, name));
            }
        }
    }

    /**
     * Convierte un mensaje de un cliente en su comando de sala y lo mete en
     * la inbox (los hilos de red no tocan la sala en directo). Los comandos
     * de selección de sala (F3 fase 7) los resuelve este gestor; el resto se
     * enruta a la sala del cliente (modo único: la sala pre-creada;
     * multi-sala: la asignada por {@link #enterRoom}).
     */
    public void dispatch(int id, Message message) {
        if (shuttingDown.get()) {
            return;
        }
        // F3 fase 7: selección de sala (resueltos por el gestor, hilo de red).
        if (message instanceof QuickPlay) {
            quickPlay(id);
            return;
        }
        if (message instanceof CreateRoom create) {
            createRoom(id, create.visibility());
            return;
        }
        if (message instanceof JoinRoom join) {
            joinByCode(id, join.code());
            return;
        }
        if (message instanceof ListRooms) {
            listPublic(id);
            return;
        }
        // El resto son comandos de la sala del cliente.
        Room target = singleRoom ? room.get() : roomOfClient.get(id);
        if (target == null) {
            // Multi-sala: el cliente aún no ha elegido sala (o ya salió).
            return;
        }
        if (message instanceof ChooseClass choose) {
            target.submit(new RoomCommand.ChooseClassMsg(id, choose.heroClass()));
        } else if (message instanceof ReadyToggle ready) {
            target.submit(new RoomCommand.ReadyToggleMsg(id, ready.ready()));
        } else if (message instanceof ConfigureMatch configure) {
            target.submit(new RoomCommand.ConfigureMatchMsg(id, configure.mapStyle(), configure.mode()));
        } else if (message instanceof SetMatchOptions options) {
            // F4 fase 5 (V6, doc 16 §2): interruptores M1-M9 y mutador;
            // la sala verifica que quien lo envía sea el anfitrión.
            target.submit(new RoomCommand.SetMatchOptionsMsg(id, options.features(), options.mutator()));
        } else if (message instanceof MoveIntent move) {
            target.submit(new RoomCommand.MoveMsg(id, move.mask()));
        } else if (message instanceof ShootIntent shoot) {
            target.submit(new RoomCommand.ShootMsg(id, shoot.direction()));
        } else if (message instanceof AbilityIntent) {
            // La dirección del mensaje se ignora (el mundo resuelve la
            // habilidad por la mirada del héroe, F1): solo importa el id.
            target.submit(new RoomCommand.AbilityMsg(id));
        } else if (message instanceof DashIntent) {
            // F4 M9 (V8, doc 16 §M9): esquiva sin payload — el mundo valida
            // interruptor, clase, peso y cooldown; la sala solo reenvía.
            target.submit(new RoomCommand.DashMsg(id));
        } else if (message instanceof Leave) {
            target.submit(new RoomCommand.LeaveMsg(id));
            if (!singleRoom && target.state() != RoomState.IN_MATCH) {
                // Fuera del lobby (partida en curso) el cliente sigue
                // asociado: su héroe queda dormido y la partida sigue.
                roomOfClient.remove(id);
            }
        } else if (message instanceof Rematch) {
            target.submit(new RoomCommand.RematchMsg(id));
        }
        // Ping: el lector de la sesión ya lo respondió con Pong; no es comando de sala.
    }

    // ------------------------------------------------------------------
    // F3 fase 7: selección de sala (multi-sala; en sala única se degradan)
    // ------------------------------------------------------------------

    /**
     * Partida rápida (doc 15 §3): la sala pública abierta <b>más antigua</b>
     * con puesto libre, o crea una pública y entra. Si el cliente ya está en
     * una sala, se ignora. En modo sala única reintenta la entrada en la
     * sala única (no hay menú de salas, doc 15 §5).
     *
     * @param playerId id del cliente
     */
    public void quickPlay(int playerId) {
        if (shuttingDown.get()) {
            return;
        }
        if (singleRoom) {
            Room current = room.get();
            if (current != null) {
                current.submit(new RoomCommand.Join(playerId, nameOf(playerId)));
            }
            return;
        }
        if (alreadyInRoom(playerId)) {
            return;
        }
        // Candidatas: públicas, abiertas y con puesto libre; orden
        // determinista (creación y, a igualdad, código — regla 4).
        List<Room> candidates = new ArrayList<>();
        for (Room candidate : rooms.values()) {
            if (candidate.isPublic() && candidate.state() == RoomState.OPEN
                    && candidate.seatedCount() < Room.SLOTS) {
                candidates.add(candidate);
            }
        }
        candidates.sort(Comparator.comparingLong(Room::createdAt).thenComparing(Room::code));
        Room target = candidates.isEmpty() ? null : candidates.get(0);
        if (target == null) {
            if (!creationAllowed(playerId)) {
                return; // ya recibió DEMASIADAS_SOLICITUDES
            }
            synchronized (roomLock) {
                if (shuttingDown.get()) {
                    return;
                }
                if (rooms.size() >= config.maxRooms()) {
                    sendTo(playerId, new ErrorMsg(ErrorCode.SERVIDOR_LLENO));
                    return;
                }
                target = createRoomLocked(playerId, RoomVisibility.PUBLIC);
            }
            lastRoomCreateMillis.put(playerId, clock.millis());
        }
        if (target != null) {
            enterRoom(playerId, target);
        }
    }

    /**
     * Crear sala (doc 15 §6): pública o privada; el creador es el anfitrión
     * (el primero en llegar). Límites del doc 15 §7: una creación cada
     * {@code roomCreateCooldownMillis} por conexión ({@code
     * DEMASIADAS_SOLICITUDES}) y {@code maxRooms} vivas
     * ({@code SERVIDOR_LLENO}). En modo sala única se ignora (no hay menú de
     * salas).
     *
     * @param playerId id del cliente
     * @param visibility pública o privada
     */
    public void createRoom(int playerId, RoomVisibility visibility) {
        if (shuttingDown.get() || singleRoom || visibility == null) {
            return;
        }
        if (alreadyInRoom(playerId)) {
            return;
        }
        if (!creationAllowed(playerId)) {
            return;
        }
        Room room;
        synchronized (roomLock) {
            if (shuttingDown.get()) {
                return;
            }
            if (rooms.size() >= config.maxRooms()) {
                sendTo(playerId, new ErrorMsg(ErrorCode.SERVIDOR_LLENO));
                return;
            }
            room = createRoomLocked(playerId, visibility);
        }
        lastRoomCreateMillis.put(playerId, clock.millis());
        enterRoom(playerId, room);
    }

    /**
     * Unirse con código (doc 15 §4): se normaliza (mayúsculas y sin
     * espacios) y se busca. Respuestas: {@code SALA_NO_EXISTE} (no existe o
     * se cerró), {@code SALA_EN_PARTIDA} (ya empezó; no admite entradas) o
     * el puesto de la sala ({@code RoomJoined}; si está llena,
     * {@code SALA_LLENA} y espera de puesto — misma regla que F2).
     *
     * @param playerId id del cliente
     * @param rawCode código tal cual lo escribió el cliente
     */
    public void joinByCode(int playerId, String rawCode) {
        if (shuttingDown.get()) {
            return;
        }
        String code = normalizeCode(rawCode);
        if (singleRoom) {
            // Sala única: el código solo vale si es el de la sala pre-creada.
            Room current = room.get();
            if (current != null && current.code().equals(code)) {
                current.submit(new RoomCommand.Join(playerId, nameOf(playerId)));
            } else {
                sendTo(playerId, new ErrorMsg(ErrorCode.SALA_NO_EXISTE));
            }
            return;
        }
        if (alreadyInRoom(playerId)) {
            return;
        }
        Room room = rooms.get(code);
        if (room == null) {
            sendTo(playerId, new ErrorMsg(ErrorCode.SALA_NO_EXISTE));
            return;
        }
        if (room.state() == RoomState.IN_MATCH) {
            sendTo(playerId, new ErrorMsg(ErrorCode.SALA_EN_PARTIDA));
            return;
        }
        enterRoom(playerId, room);
    }

    /**
     * Responde a {@code ListRooms} con las salas públicas (doc 15 §6):
     * orden determinista (creación y código). Las que están en partida se
     * incluyen —se ven pero no se unen (15 §2)—; las privadas nunca.
     *
     * @param playerId id del cliente que pidió la lista
     */
    public void listPublic(int playerId) {
        if (shuttingDown.get()) {
            return;
        }
        List<Room> source = new ArrayList<>(allRooms());
        source.sort(Comparator.comparingLong(Room::createdAt).thenComparing(Room::code));
        List<RoomInfo> infos = new ArrayList<>();
        for (Room room : source) {
            if (room.isPublic()) {
                infos.add(new RoomInfo(room.code(), room.seatedCount(), Room.SLOTS,
                        room.currentMapStyle(), room.state()));
            }
        }
        sendTo(playerId, new RoomList(infos));
    }

    /**
     * Regla del doc 15 §7: una creación de sala cada
     * {@code roomCreateCooldownMillis} por conexión. El id de cliente es
     * único por conexión y el lector de cada sesión procesa sus mensajes en
     * un solo hilo, así que el mapa no necesita sincronización extra.
     *
     * @return false si el cliente debe esperar (ya recibió el error)
     */
    private boolean creationAllowed(int playerId) {
        Long last = lastRoomCreateMillis.get(playerId);
        long now = clock.millis();
        if (last != null && now - last < config.roomCreateCooldownMillis()) {
            sendTo(playerId, new ErrorMsg(ErrorCode.DEMASIADAS_SOLICITUDES));
            return false;
        }
        return true;
    }

    /** Crea y arranca una sala con código único (lo llama el holder del candado). */
    private Room createRoomLocked(int playerId, RoomVisibility visibility) {
        String code = newCode(rooms.keySet(), seedRandom);
        Room room = new Room(code, config, clock, this, mapGenerator, seedRandom, visibility);
        rooms.put(code, room);
        room.start();
        LOG.info(() -> "sala " + code + " creada (" + visibility + ") por el cliente " + playerId);
        return room;
    }

    /** Asocia al cliente con la sala y le pide el puesto (la sala decide). */
    private void enterRoom(int playerId, Room room) {
        roomOfClient.put(playerId, room);
        room.submit(new RoomCommand.Join(playerId, nameOf(playerId)));
    }

    /**
     * ¿El cliente ya está en una sala? Si la asociación apunta a una sala que
     * lo recuerda como presente ({@link Room#stillHas}), el comando de
     * selección se ignora (no se puede estar en dos salas). Si la asociación
     * quedó obsoleta (salió justo al terminar una partida), se limpia y
     * devuelve false.
     */
    private boolean alreadyInRoom(int playerId) {
        Room room = roomOfClient.get(playerId);
        if (room == null) {
            return false;
        }
        if (room.stillHas(playerId)) {
            return true;
        }
        roomOfClient.remove(playerId);
        return false;
    }

    /** @return las salas vivas (modo único: la pre-creada; multi: el registro). */
    private Collection<Room> allRooms() {
        if (singleRoom) {
            Room current = room.get();
            return current == null ? List.of() : List.of(current);
        }
        return rooms.values();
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
        lastRoomCreateMillis.remove(id);
        if (shuttingDown.get()) {
            return;
        }
        if (singleRoom) {
            Room current = room.get();
            if (current != null) {
                current.submit(new RoomCommand.Disconnect(id));
            }
        } else {
            Room room = roomOfClient.remove(id);
            if (room != null) {
                room.submit(new RoomCommand.Disconnect(id));
            }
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
     * La sala se cerró por estar vacía (plazo de {@code
     * config.emptyRoomCloseMillis()}): en modo sala única se re-abre una sala
     * nueva con el <b>mismo código</b> (decisión 9: el código sobrevive al
     * cierre); en modo multi-sala se retira del registro y el código queda
     * libre (F3 fase 7).
     */
    public void roomClosed(String code) {
        if (shuttingDown.get()) {
            return;
        }
        if (singleRoom) {
            Room old = room.get();
            Room fresh = new Room(code, config, clock, this, mapGenerator, seedRandom);
            if (room.compareAndSet(old, fresh)) {
                fresh.start();
                old.stop();
            }
            return;
        }
        Room gone = rooms.remove(code);
        if (gone != null) {
            gone.stop();
            // La sala solo se cierra vacía, así que no debería quedar nadie
            // asociado; se limpia por si acaso (asociaciones colgadas).
            roomOfClient.values().removeIf(r -> r == gone);
        }
    }

    /**
     * Genera un código de sala de 4 letras (alfabeto sin I ni O).
     *
     * @param random aleatorio con semilla inyectada (determinismo, regla 4)
     */
    public static String generateRoomCode(Random random) {
        StringBuilder sb = new StringBuilder(4);
        for (int i = 0; i < 4; i++) {
            sb.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
        }
        return sb.toString();
    }

    /**
     * Genera un código de 4 letras no usado (doc 15 §4: {@code do/while}
     * contra los códigos en uso; 24⁴ = 331 776 posibles, con {@code maxRooms}
     * salas no hay colisiones prácticas y el bucle las evita igual).
     *
     * @param inUse códigos ocupados (se lee bajo el candado {@code roomLock})
     * @param random aleatorio con semilla inyectada (regla 4)
     * @return un código libre
     */
    static String newCode(Set<String> inUse, Random random) {
        String code;
        do {
            code = generateRoomCode(random);
        } while (inUse.contains(code));
        return code;
    }

    /**
     * Normaliza un código recibido (doc 15 §4): mayúsculas y sin espacios
     * ({@code " kqtr "} → {@code KQTR}). No valida el alfabeto: un código
     * imposible simplemente no existe ({@code SALA_NO_EXISTE}).
     *
     * @param raw código tal cual lo escribió el cliente (puede ser null)
     * @return el código normalizado (cadena vacía si {@code raw} era null)
     */
    public static String normalizeCode(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (!Character.isWhitespace(c)) {
                sb.append(Character.toUpperCase(c));
            }
        }
        return sb.toString();
    }

    /** @return la sala única en modo sala única (la usan los tests); {@code null} en multi-sala. */
    public Room currentRoom() {
        return singleRoom ? room.get() : null;
    }

    /**
     * @return la sala con ese código en modo multi-sala, o {@code null} si no
     *         existe (la usan los tests; en modo sala única usa
     *         {@link #currentRoom()})
     */
    public Room roomByCode(String code) {
        return singleRoom ? null : rooms.get(code);
    }

    /** @return cuántas salas vivas hay (modo multi-sala; en sala única, 0 o 1). */
    public int roomCount() {
        return singleRoom ? (room.get() == null ? 0 : 1) : rooms.size();
    }

    /**
     * @return los códigos de las salas vivas en orden determinista (los
     *         usan los tests; en modo sala única devuelve el de la única)
     */
    public java.util.List<String> roomCodes() {
        java.util.List<String> codes = new ArrayList<>();
        for (Room room : allRooms()) {
            codes.add(room.code());
        }
        java.util.Collections.sort(codes);
        return codes;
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
     * Apaga el gestor (lo llama {@link GameServer#stop()}): detiene las
     * salas, avisa a cada conexión con {@code ErrorMsg(SERVIDOR_CERRADO)} y
     * cierra su sesión para que los clientes vuelvan al menú con un mensaje
     * claro (doc 13 §4.2, regla 5). Idempotente.
     */
    public void shutdown() {
        if (!shuttingDown.compareAndSet(false, true)) {
            return;
        }
        if (singleRoom) {
            Room current = room.get();
            if (current != null) {
                current.stop();
            }
        } else {
            for (Room room : rooms.values()) {
                room.stop();
            }
            rooms.clear();
            roomOfClient.clear();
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
        lastRoomCreateMillis.clear();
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