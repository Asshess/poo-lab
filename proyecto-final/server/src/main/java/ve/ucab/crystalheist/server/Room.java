package ve.ucab.crystalheist.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Logger;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.map.GeneratedMap;
import ve.ucab.crystalheist.map.MapGenerator;
import ve.ucab.crystalheist.map.RuleBasedMapGenerator;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.net.ErrorCode;
import ve.ucab.crystalheist.net.ErrorMsg;
import ve.ucab.crystalheist.net.GameMode;
import ve.ucab.crystalheist.net.MapStyle;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.RoomJoined;
import ve.ucab.crystalheist.net.RoomState;
import ve.ucab.crystalheist.net.RoomUpdate;
import ve.ucab.crystalheist.net.RoomVisibility;
import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.MatchRules;
import ve.ucab.crystalheist.rules.Mutator;
import ve.ucab.crystalheist.util.Clock;

/**
 * Sala de juego (docs 04 §3 y 15 §5): máquina de estados
 * {@code OPEN → COUNTDOWN → IN_MATCH → FINISHED → OPEN} (y {@code CLOSED}
 * cuando la sala vacía cumple el plazo de cierre; en el modo sala única el
 * {@link RoomManager} la re-abre conservando el código — decisión 9 de F2 —
 * y en el modo multi-sala la retira del registro, F3 fase 7).
 *
 * <p>F3 fase 7 (doc 15 §3): el servidor online puede alojar varias salas a
 * la vez ({@code maxRooms = 4}); cada una es esta misma clase con su hilo y
 * su {@code RoomManager} la enruta por código. La visibilidad (pública o
 * privada) es fija al crearse; los accesores {@link #seatedCount()},
 * {@link #createdAt()}, {@link #currentMapStyle()} y {@link #stillHas(int)}
 * los lee el hilo del manager (datos volátiles o concurrentes; el estado de
 * juego sigue siendo exclusivo del hilo de la sala).</p>
 *
 * <p>Regla de hilos (doc 04 §3): <b>un único hilo procesa la sala</b>. Los
 * hilos de red solo meten {@link RoomCommand} en la {@code inbox}
 * ({@link ConcurrentLinkedQueue}); por eso esta clase no tiene
 * {@code synchronized} (audit de la fase 2 de {@code docs/PROMPT-F2.md}).
 * El hilo espera en la inbox (sin busy-wait) <b>o hasta el próximo
 * plazo</b> (vencimiento del countdown, siguiente tick de partida, cierre
 * de sala vacía) y avanza los temporizadores contra el {@link Clock}
 * inyectado: los temporizadores corren aunque no lleguen comandos.</p>
 *
 * <p>Reglas de lobby (decisiones 8 y 9): el anfitrión es el primero en
 * llegar; si se va, el rol pasa al siguiente por orden de llegada. El
 * inicio es automático: sala llena (3) y los 3 listos → COUNTDOWN →
 * partida. Un cliente que llega con la sala llena recibe
 * {@code SALA_LLENA} y queda a la espera de un puesto con la conexión
 * viva. Un jugador sin clase al empezar entra de {@link HeroClass#SHOOTER}
 * (por defecto).</p>
 */
public final class Room {

    private static final Logger LOG = Logger.getLogger(Room.class.getName());
    static final int SLOTS = 3;

    private final String code;
    private final ServerConfig config;
    private final Clock clock;
    private final RoomManager manager;
    private final MapGenerator mapGenerator;
    private final Random seedRandom;
    private final ConcurrentLinkedQueue<RoomCommand> inbox = new ConcurrentLinkedQueue<>();
    /** F3 fase 7: pública (sale en la lista y la usa la rápida) o privada. */
    private final RoomVisibility visibility;
    /** F3 fase 7: instante de creación (el manager ordena por él; reloj inyectado). */
    private final long createdAt;

    // Estado del lobby (solo lo toca el hilo de la sala).
    private final List<Seat> seats = new ArrayList<>();
    private final List<Integer> waiters = new ArrayList<>();
    /**
     * F3 fase 7: ids de quienes están en la sala (sentados o esperando),
     * visible al hilo del manager para el guard de "ya estás en una sala"
     * y para {@link #stillHas(int)}. Lo mantiene el hilo de la sala; la
     * lectura externa es tolerante a un instante de desfase (el guard solo
     * decide si ignorar o no un comando de selección de sala).
     */
    private final java.util.Set<Integer> presentIds =
            java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** volatile: el manager lo lee (red) para la lista de públicas (F3 fase 7). */
    private volatile MapStyle mapStyle = MapStyle.LABERINTO;
    private GameMode mode = GameMode.EXTRACCION;
    /**
     * Opciones de F4 (V6, doc 16 §2): interruptores M1-M9 y mutador que el
     * anfitrión elige en el lobby ({@code SetMatchOptions}); solo los toca
     * el hilo de la sala, como {@code mode}. Arrancan con {@link
     * Features#DEFAULT} (propuesta de la compuerta arcade) y mutador
     * {@link Mutator#NONE}; se conservan entre revanchas.
     */
    private Features features = Features.DEFAULT;
    private Mutator mutator = Mutator.NONE;
    private long seed;
    private volatile RoomState state = RoomState.OPEN;
    /** F3 fase 7: puestos ocupados (lo lee el manager para quickPlay/list). */
    private volatile int seated;

    // Estado de partida (solo lo toca el hilo de la sala).
    private MatchSession session;
    private GameLoop loop;
    private long countdownStartedAt = -1;
    private long emptySince = -1;
    /**
     * F4 fase 4: instante de la última actividad de la sala (un comando de
     * jugador o el retorno al lobby tras una partida). Una sala {@code OPEN}
     * con jugadores pero inactiva {@code inactiveRoomCloseMillis} (10 min, doc
     * 15 §3) se cierra. Solo lo toca el hilo de la sala.
     */
    private long lastActivityMillis;
    private Thread thread;
    private volatile boolean closed;

    /** Puesto del lobby. */
    private static final class Seat {
        final int playerId;
        final String name;
        HeroClass heroClass;
        boolean ready;

        Seat(int playerId, String name) {
            this.playerId = playerId;
            this.name = name;
        }
    }

    Room(String code, ServerConfig config, Clock clock, RoomManager manager) {
        this(code, config, clock, manager, RuleBasedMapGenerator.standard(), new Random(0L),
                RoomVisibility.PUBLIC);
    }

    /**
     * Construye la sala con generador de mapas y fuente de semillas
     * inyectados (regla 4: aleatoriedad con {@code Random} inyectado; los
     * tests usan {@code FixedMapGenerator} para geometría conocida).
     *
     * @param mapGenerator generador de mapas de la partida
     * @param seedRandom aleatorio del que se saca la semilla de cada partida
     */
    Room(String code, ServerConfig config, Clock clock, RoomManager manager,
            MapGenerator mapGenerator, Random seedRandom) {
        this(code, config, clock, manager, mapGenerator, seedRandom, RoomVisibility.PUBLIC);
    }

    /**
     * Construye la sala con visibilidad explícita (F3 fase 7: el manager la
     * usa para crear públicas y privadas; el resto queda como PUBLIC).
     *
     * @param mapGenerator generador de mapas de la partida
     * @param seedRandom aleatorio del que se saca la semilla de cada partida
     * @param visibility pública o privada (no nulable)
     */
    Room(String code, ServerConfig config, Clock clock, RoomManager manager,
            MapGenerator mapGenerator, Random seedRandom, RoomVisibility visibility) {
        if (mapGenerator == null) {
            throw new NullPointerException("mapGenerator no puede ser null");
        }
        if (seedRandom == null) {
            throw new NullPointerException("seedRandom no puede ser null");
        }
        if (visibility == null) {
            throw new NullPointerException("visibility no puede ser null");
        }
        this.code = code;
        this.config = config;
        this.clock = clock;
        this.manager = manager;
        this.mapGenerator = mapGenerator;
        this.seedRandom = seedRandom;
        this.visibility = visibility;
        this.createdAt = clock.millis();
        this.lastActivityMillis = clock.millis();
        this.seed = nextSeed();
    }

    /** @return el estado actual del lobby (lo consultan los tests). */
    long seed() {
        return seed;
    }

    /** @return una semilla nueva, no negativa, del generador inyectado. */
    private long nextSeed() {
        return seedRandom.nextLong() & Long.MAX_VALUE;
    }

    /** Arranca el hilo de la sala. */
    void start() {
        thread = new Thread(this::run, "sala-" + code);
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * Cierra la sala (la usa el {@link RoomManager} al re-aperturarla):
     * el hilo termina en la próxima iteración.
     *
     * <p>El flag {@code closed} es {@code volatile}: la escritura desde el
     * hilo del manager es visible al hilo de la sala sin bloqueo (y el
     * {@link Thread#interrupt()} despierta la espera si está dormido). Por
     * eso la sala no necesita {@code synchronized} (audit de la fase 2).</p>
     */
    void stop() {
        closed = true;
        if (thread != null) {
            thread.interrupt();
        }
    }

    /** @return el código de la sala (4 letras). */
    public String code() {
        return code;
    }

    /** @return el estado actual (lo consultan los tests). */
    public RoomState state() {
        return state;
    }

    /** @return la visibilidad de la sala (F3 fase 7; fija al crearse). */
    public RoomVisibility visibility() {
        return visibility;
    }

    /** @return true si la sala es pública (sale en la lista y la usa la rápida). */
    public boolean isPublic() {
        return visibility == RoomVisibility.PUBLIC;
    }

    /** @return puestos ocupados ahora (0–{@link #SLOTS}); lo lee el manager. */
    public int seatedCount() {
        return seated;
    }

    /** @return instante de creación (reloj inyectado); el manager ordena por él. */
    public long createdAt() {
        return createdAt;
    }

    /**
     * @return el estilo de mapa vigente (lectura externa tolerante: el
     *         manager lo usa para la lista de públicas; lo escribe el hilo
     *         de la sala al configurar)
     */
    public MapStyle currentMapStyle() {
        return mapStyle;
    }

    /**
     * F3 fase 7: ¿el cliente sigue en esta sala (sentado o esperando)? El
     * manager lo consulta antes de enrutar un comando de selección de sala:
     * si aún está presente, el comando se ignora (ya está en una sala).
     *
     * @param playerId id del cliente
     * @return true si sigue presente
     */
    public boolean stillHas(int playerId) {
        return presentIds.contains(playerId);
    }

    /** @return la semilla del próximo mapa. */
    public long nextMatchSeed() {
        return seed;
    }

    /** Mete un comando en la inbox (lo llaman los hilos de red). */
    void submit(RoomCommand command) {
        inbox.add(command);
    }

    private void run() {
        while (true) {
            try {
                runOnce();
            } catch (RuntimeException e) {
                // Un fallo inesperado no debe matar el hilo de la sala en
                // silencio: se registra con pila y la sala sigue (el estado
                // se reconstruye en la siguiente iteración o al re-aperturar).
                LOG.log(java.util.logging.Level.SEVERE, e,
                        () -> "sala " + code + ": fallo en runOnce");
            }
            if (closed) {
                return;
            }
            waitForWork();
        }
    }

    /**
     * Espera breve (sin busy-wait) para que el hilo vuelva a
     * {@link #run()} y {@link #runOnce()} avance los temporizadores
     * (countdown, game loop, cierre de sala vacía) <b>aunque no lleguen
     * comandos</b>: los plazos se evalúan contra el {@link Clock} en cada
     * iteración, no solo cuando la inbox tiene trabajo.
     */
    private void waitForWork() {
        try {
            Thread.sleep(10);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Una iteración del hilo de la sala: drena la inbox y avanza los
     * temporizadores (reloj inyectado). Los tests la llaman sin hilo.
     */
    void runOnce() {
        drainInbox();
        long now = clock.millis();
        if (state == RoomState.COUNTDOWN && now - countdownStartedAt >= config.countdownMillis()) {
            startMatch();
        }
        if (state == RoomState.IN_MATCH) {
            loop.advance(now);
            if (session.matchEnded()) {
                endMatch();
            }
        }
        if (state == RoomState.OPEN) {
            if (seats.isEmpty() && waiters.isEmpty()) {
                if (emptySince < 0) {
                    emptySince = now;
                } else if (now - emptySince >= config.emptyRoomCloseMillis()) {
                    closeRoom();
                }
            } else {
                emptySince = -1;
                // F4 fase 4 (doc 15 §3): sala OPEN con jugadores pero SIN
                // actividad (nadie listo ni actuando) se cierra a los 10 min.
                // La actividad la reinicia touchActivity() (cada comando de
                // jugador y el retorno al lobby tras partida). Una sala en
                // partida no llega aquí (state != OPEN) y la vacía cierra antes
                // a los 10 s — este plazo no la pisa.
                if (now - lastActivityMillis >= config.inactiveRoomCloseMillis()) {
                    closeRoom("sin actividad 10 min");
                }
            }
        }
    }

    private void drainInbox() {
        RoomCommand command;
        while ((command = inbox.poll()) != null) {
            try {
                handle(command);
            } catch (RuntimeException e) {
                RoomCommand failed = command;
                LOG.warning(() -> "sala " + code + ": fallo procesando "
                        + failed + ": " + e.getMessage());
            }
        }
    }

    private void handle(RoomCommand command) {
        if (closed) {
            return;
        }
        // F4 fase 4: todo comando de jugador es actividad — reinicia el plazo
        // de cierre por inactividad (doc 15 §3). El check solo corre en salas
        // OPEN, así que tocar durante una partida es inocuo (afterMatch lo
        // vuelve a reiniciar al terminar).
        touchActivity();
        if (command instanceof RoomCommand.Join join) {
            handleJoin(join);
        } else if (command instanceof RoomCommand.ChooseClassMsg choose) {
            handleChooseClass(choose);
        } else if (command instanceof RoomCommand.ReadyToggleMsg ready) {
            handleReady(ready);
        } else if (command instanceof RoomCommand.ConfigureMatchMsg configure) {
            handleConfigure(configure);
        } else if (command instanceof RoomCommand.SetMatchOptionsMsg options) {
            handleSetMatchOptions(options);
        } else if (command instanceof RoomCommand.MoveMsg move) {
            if (state == RoomState.IN_MATCH) {
                session.applyMove(move.playerId(), move.mask());
            }
        } else if (command instanceof RoomCommand.ShootMsg shoot) {
            if (state == RoomState.IN_MATCH) {
                session.applyShoot(shoot.playerId(), shoot.direction());
            }
        } else if (command instanceof RoomCommand.AbilityMsg ability) {
            if (state == RoomState.IN_MATCH) {
                session.applyAbility(ability.playerId());
            }
        } else if (command instanceof RoomCommand.DashMsg dash) {
            // F4 M9 (V8, doc 16 §M9): esquiva — el World valida todo
            // (interruptor, clase, peso, cooldown); la sala solo reenvía.
            if (state == RoomState.IN_MATCH) {
                session.applyDash(dash.playerId());
            }
        } else if (command instanceof RoomCommand.LeaveMsg leave) {
            if (state == RoomState.IN_MATCH) {
                session.markDormant(leave.playerId());
            } else {
                removeSeat(leave.playerId());
            }
        } else if (command instanceof RoomCommand.RematchMsg rematch) {
            handleRematch(rematch);
        } else if (command instanceof RoomCommand.Disconnect disconnect) {
            if (state == RoomState.IN_MATCH) {
                session.markDormant(disconnect.playerId());
            } else {
                removeSeat(disconnect.playerId());
            }
        }
    }

    private void handleJoin(RoomCommand.Join join) {
        // Guard (F3 fase 7): un cliente que ya está en la sala (sentado o
        // esperando) ignora un Join repetido — con salas múltiples el
        // manager puede reenviarlo (p. ej. QuickPlay en sala única).
        if (presentIds.contains(join.playerId())) {
            return;
        }
        presentIds.add(join.playerId());
        if (state == RoomState.OPEN && seats.size() < SLOTS) {
            seats.add(new Seat(join.playerId(), join.name()));
            seated = seats.size();
            manager.sendTo(join.playerId(),
                    new RoomJoined(code, hostId(), seats.size() - 1));
            broadcastUpdate();
        } else {
            // Sala llena o en partida: conexión viva esperando un puesto.
            waiters.add(join.playerId());
            manager.sendTo(join.playerId(), new ErrorMsg(ErrorCode.SALA_LLENA));
            broadcastUpdate();
        }
    }

    private void handleChooseClass(RoomCommand.ChooseClassMsg choose) {
        if (state == RoomState.IN_MATCH) {
            manager.sendTo(choose.playerId(), new ErrorMsg(ErrorCode.SALA_EN_PARTIDA));
            return;
        }
        Seat seat = seatOf(choose.playerId());
        if (seat == null) {
            return;
        }
        seat.heroClass = choose.heroClass();
        broadcastUpdate();
    }

    private void handleReady(RoomCommand.ReadyToggleMsg ready) {
        if (state == RoomState.IN_MATCH) {
            manager.sendTo(ready.playerId(), new ErrorMsg(ErrorCode.SALA_EN_PARTIDA));
            return;
        }
        Seat seat = seatOf(ready.playerId());
        if (seat == null) {
            return;
        }
        seat.ready = ready.ready();
        if (state == RoomState.COUNTDOWN) {
            if (!allReady()) {
                state = RoomState.OPEN; // des-listó: vuelve el lobby
            }
            broadcastUpdate();
            return;
        }
        if (allReady()) {
            countdownStartedAt = clock.millis();
            state = RoomState.COUNTDOWN;
        }
        broadcastUpdate();
    }

    /**
     * Revancha (F3 fase 7, doc 15 §2): marca listo a quien la pidió. Solo
     * tiene efecto en lobby abierto; en cuenta regresiva se ignora (ya va a
     * empezar) y en partida recibe {@code SALA_EN_PARTIDA}. Cuando los tres
     * están listos arranca la cuenta (misma ruta que {@code ReadyToggle}).
     */
    private void handleRematch(RoomCommand.RematchMsg rematch) {
        if (state == RoomState.IN_MATCH) {
            manager.sendTo(rematch.playerId(), new ErrorMsg(ErrorCode.SALA_EN_PARTIDA));
            return;
        }
        if (state != RoomState.OPEN) {
            return; // COUNTDOWN: la cuenta ya arrancó; FINISHED/CLOSED: nada que hacer
        }
        Seat seat = seatOf(rematch.playerId());
        if (seat == null) {
            return; // no está en la sala (o ya se fue)
        }
        seat.ready = true;
        if (allReady()) {
            countdownStartedAt = clock.millis();
            state = RoomState.COUNTDOWN;
        }
        broadcastUpdate();
    }

    private void handleConfigure(RoomCommand.ConfigureMatchMsg configure) {
        if (state == RoomState.IN_MATCH) {
            manager.sendTo(configure.playerId(), new ErrorMsg(ErrorCode.SALA_EN_PARTIDA));
            return;
        }
        if (hostId() != configure.playerId()) {
            manager.sendTo(configure.playerId(), new ErrorMsg(ErrorCode.NO_ERES_ANFITRION));
            return;
        }
        mapStyle = configure.mapStyle();
        mode = configure.mode();
        broadcastUpdate();
    }

    /**
     * Opciones de F4 (V6, doc 16 §2): interruptores M1-M9 y mutador; solo
     * el anfitrión y solo en lobby abierto. Con el flag {@code mutators}
     * apagado la partida se juega con {@link Mutator#NONE} —la sala lo
     * normaliza aquí y el {@code RoomUpdate} difundido refleja el valor
     * real, así el lobby nunca miente.
     */
    private void handleSetMatchOptions(RoomCommand.SetMatchOptionsMsg options) {
        if (state == RoomState.IN_MATCH) {
            manager.sendTo(options.playerId(), new ErrorMsg(ErrorCode.SALA_EN_PARTIDA));
            return;
        }
        if (hostId() != options.playerId()) {
            manager.sendTo(options.playerId(), new ErrorMsg(ErrorCode.NO_ERES_ANFITRION));
            return;
        }
        features = options.features();
        mutator = features.mutators() ? options.mutator() : Mutator.NONE;
        broadcastUpdate();
    }

    private void removeSeat(int playerId) {
        boolean wasWaiter = waiters.remove(Integer.valueOf(playerId));
        boolean wasSeat = seats.removeIf(s -> s.playerId == playerId);
        if (!wasSeat && !wasWaiter) {
            return;
        }
        presentIds.remove(playerId);
        seated = seats.size();
        if (state == RoomState.COUNTDOWN) {
            state = RoomState.OPEN;
        }
        // Promueve los que estaban esperando, por orden de llegada.
        while (!waiters.isEmpty() && seats.size() < SLOTS) {
            int promoted = waiters.remove(0);
            seats.add(new Seat(promoted, manager.nameOf(promoted)));
            manager.sendTo(promoted, new RoomJoined(code, hostId(), seats.size() - 1));
        }
        seated = seats.size();
        broadcastUpdate();
    }

    private void startMatch() {
        GeneratedMap generated = mapGenerator.generate(seed,
                ve.ucab.crystalheist.map.MapStyle.from(mapStyle));
        if (generated.fallback()) {
            LOG.warning(() -> "sala " + code + ": mapa de respaldo (semilla " + seed
                    + ", estilo " + mapStyle + ")");
        }
        WorldMap map = generated.map();
        // F4 fase 5a (doc 16 §M3): el mutador elegido en el lobby deriva
        // las reglas de balance que consume el mundo (Strategy). Con
        // Mutator.NONE los valores son idénticos a GameConfig.
        MatchRules rules = MatchRules.of(mutator);
        // F4 (doc 16 §2): los interruptores elegidos en el lobby (panel
        // --dev) se inyectan en el mundo: M1 ruido y M2 sobrecarga corren
        // solo con sus flags encendidos (Features.DEFAULT los trae prendidos).
        World world = new World(map, new Random(seed), rules, features);
        List<MatchSession.MatchPlayer> players = new ArrayList<>(seats.size());
        for (int i = 0; i < seats.size(); i++) {
            Seat seat = seats.get(i);
            HeroClass heroClass = seat.heroClass == null ? HeroClass.SHOOTER : seat.heroClass;
            players.add(new MatchSession.MatchPlayer(seat.playerId, seat.name, heroClass, i));
            // el índice de jugador (i+1) casa con el spawn y la zona que
            // MatchStart manda para ese puesto (respawn y depósito, fase 2)
            world.addHero(HeroFactory.create(seat.playerId, seat.name, heroClass,
                    map.spawnCenter(i + 1), rules), i + 1);
        }
        // RF-07…09: las partidas con sala spawnean los guardias del mapa
        // (casillas 'G'); el modo solo, que corre en el cliente
        // (LocalSession), no spawna guardias.
        world.spawnInitialGuards();
        // M7 (F4 fase 9, doc 16 §M7): las cámaras (casillas 'K') van desde
        // el inicio, pero solo con el interruptor guardVariety prendido —
        // sin guardias a quienes alertar, alertarían a nadie.
        if (features.guardVariety()) {
            world.spawnCameras();
        }
        session = new MatchSession(world, seed, mapStyle, features, mutator, players,
                message -> {
                    for (Seat seat : seats) {
                        manager.sendTo(seat.playerId, message);
                    }
                }, config.dormantTicks());
        loop = new GameLoop(session);
        int host = hostId();
        for (Seat seat : seats) {
            manager.sendTo(seat.playerId, session.buildMatchStart(host));
        }
        state = RoomState.IN_MATCH;
        LOG.info(() -> "sala " + code + ": partida empezó con " + seats.size()
                + " jugadores (semilla " + seed + ", estilo " + mapStyle
                + ", mutador " + mutator + ")");
    }

    private void endMatch() {
        LOG.info(() -> "sala " + code + ": partida terminó, vuelve el lobby");
        session = null;
        loop = null;
        afterMatch();
    }

    /**
     * Deja la sala en el lobby: limpia los listos y sortea la semilla del
     * próximo mapa (la revancha se juega en un mapa distinto).
     */
    private void afterMatch() {
        for (Seat seat : seats) {
            seat.ready = false;
        }
        seed = nextSeed();
        state = RoomState.OPEN;
        // F4 fase 4: el retorno al lobby es actividad — sin esto, una sala
        // cuya partida acabó de durar más de 10 min se cerraría al instante
        // (lastActivityMillis quedaría con el del último comando previo).
        touchActivity();
        broadcastUpdate();
    }

    /**
     * F4 fase 4: reinicia el plazo de cierre por inactividad (doc 15 §3). Lo
     * llama el hilo de la sala en cada comando de jugador y al volver al
     * lobby tras una partida ({@link #afterMatch}). Solo lo toca el hilo de
     * la sala (misma regla que el resto del estado del lobby).
     */
    private void touchActivity() {
        lastActivityMillis = clock.millis();
    }

    private void closeRoom() {
        closeRoom("vacía");
    }

    private void closeRoom(String reason) {
        // En el diseño de sala única de F2 esto cicla cada 10 s mientras no
        // hay jugadores (test f lo exige): se loguea a FINE para no inundar
        // el log INFO (los eventos que importan al operador —código de sala,
        // conexiones, inicio de partida— siguen en INFO).
        LOG.fine(() -> "sala " + code + ": " + reason + ", se cierra (re-apertura con el mismo código)");
        state = RoomState.CLOSED;
        manager.roomClosed(code);
    }

    /** @return el id del anfitrión (el primero en llegar) o {@code -1}. */
    private int hostId() {
        return seats.isEmpty() ? -1 : seats.get(0).playerId;
    }

    private boolean allReady() {
        if (seats.size() < SLOTS) {
            return false;
        }
        for (Seat seat : seats) {
            if (!seat.ready) {
                return false;
            }
        }
        return true;
    }

    private Seat seatOf(int playerId) {
        for (Seat seat : seats) {
            if (seat.playerId == playerId) {
                return seat;
            }
        }
        return null;
    }

    /** Envía el estado completo del lobby a todos los presentes (y a los que esperan). */
    private void broadcastUpdate() {
        List<RoomUpdate.RoomPlayer> players = new ArrayList<>(seats.size());
        int host = hostId();
        for (int i = 0; i < seats.size(); i++) {
            Seat seat = seats.get(i);
            players.add(new RoomUpdate.RoomPlayer(seat.playerId, seat.name, i,
                    seat.heroClass, seat.ready, seat.playerId == host));
        }
        Message update = new RoomUpdate(code, players, mapStyle, mode, state, seed,
                visibility, mutator, features);
        for (Seat seat : seats) {
            manager.sendTo(seat.playerId, update);
        }
        for (int waiter : waiters) {
            manager.sendTo(waiter, update);
        }
    }
}
