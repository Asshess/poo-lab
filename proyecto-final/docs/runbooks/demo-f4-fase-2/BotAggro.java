import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.model.Direction;
import ve.ucab.crystalheist.net.ChooseClass;
import ve.ucab.crystalheist.net.CreateRoom;
import ve.ucab.crystalheist.net.ErrorMsg;
import ve.ucab.crystalheist.net.EventKind;
import ve.ucab.crystalheist.net.GameEventMsg;
import ve.ucab.crystalheist.net.Hello;
import ve.ucab.crystalheist.net.HelloAccepted;
import ve.ucab.crystalheist.net.MatchEnd;
import ve.ucab.crystalheist.net.MatchStart;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.MessageCodec;
import ve.ucab.crystalheist.net.MoveIntent;
import ve.ucab.crystalheist.net.Ping;
import ve.ucab.crystalheist.net.Protocol;
import ve.ucab.crystalheist.net.QuickPlay;
import ve.ucab.crystalheist.net.ReadyToggle;
import ve.ucab.crystalheist.net.Rematch;
import ve.ucab.crystalheist.net.RoomJoined;
import ve.ucab.crystalheist.net.RoomVisibility;
import ve.ucab.crystalheist.net.ShootIntent;
import ve.ucab.crystalheist.net.Snapshot;
import ve.ucab.crystalheist.net.Snapshot.SnapshotHero;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.Socket;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Bot de prueba del runbook de efectos de F4 fase 2 (PROMPT-F4 §7: «recorrido
 * vivo con pixel scan de los efectos cazables —destello, viñeta, número
 * flotante—»): por socket real (mismo protocolo que el cliente gráfico,
 * VERSION 5) <b>agrea a Ana</b> (el cliente gráfico en Xvfb, héroe id 3):
 * la persigue por BFS hasta tener línea de visión y le dispara hasta dejarla
 * en vida baja ({@link #STOP_HP_FRACTION}), donde se detiene para que la
 * viñeta roja (A11) y el latido queden pintados de forma sostenida.
 *
 * <p>Es una variante mínima de {@code BotDod} (mismo esqueleto de red, BFS y
 * disparo): cambia el objetivo (Ana en vez de cristales) y el blanco del
 * disparo (Ana en vez de guardias). No juega Extracción: no recoge ni
 * deposita, así que la partida no termina antes de tiempo y hay ventana de
 * captura. El proyectil tiene 8 orientaciones y golpea al primer héroe de su
 * rayo (sin alcance máximo hasta muro), así que con línea de visión conecta.</p>
 *
 * <p>Marcas que lee el runbook (una por línea, con flush):
 * {@code ID=n}, {@code PEDIDO quick}, {@code SALA code=… slot=…},
 * {@code LISTO}, {@code MATCHSTART seed=… …}, {@code AGRO shot anaHp=…/… t=…}
 * (cada disparo a Ana), {@code EV <KIND> hero=… t=…} (todos los eventos,
 * incluidos {@code HERO_DAMAGED hero=3}), {@code HB … guards=N …},
 * {@code MATCHEND …}, {@code ERROREMSG code=…} (sale con código 2),
 * {@code TIMEOUT_BOT}, {@code READER_END …}, {@code SIN_MATCHEND}.</p>
 *
 * <p>No es código de producción: vive en {@code docs/runbooks} y se
 * compila contra {@code core/target/classes}, igual que BotDod/BotFase5/7.
 * Sin libGDX, sin Swing.</p>
 *
 * <p>Uso: {@code java -cp core/target/classes:<work> BotAggro <host>
 * <port> <name> <quick|create>}.</p>
 */
public final class BotAggro {

    /** Momento de arranque del bot: marca temporal de los EV (DoD F3). */
    private static final long INICIO_MS = System.currentTimeMillis();

    /** Tick de lógica: 100 ms (10 intenciones/s; el límite son 60 msg/s). */
    private static final long TICK_MILLIS = 100;
    private static final long PING_MILLIS = 2_000;
    private static final long SHOOT_INTERVAL_MILLIS = 350;
    /** Distancia a la que el bot dispara a Ana (celdas). */
    private static final double SHOOT_RANGE = 4.5;
    /**
     * Id del héroe que el bot agrea: Ana, el cliente gráfico (el runbook
     * hace que Ana entre en tercera posición, así que su id es 3).
     */
    private static final int ANA_ID = 3;
    /**
     * Fracción de vida por debajo de la cual el aggro SE DETIENE: en vez de
     * matar a Ana, la deja en vida baja para que la viñeta roja (A11) y el
     * latido queden pintados de forma sostenida y se puedan capturar.
     */
    private static final double STOP_HP_FRACTION = 0.15;
    /** Al acercarse a un waypoint a menos de esto (celdas), pasa al siguiente. */
    private static final double WAYPOINT_TOL = 0.3;
    private static final long GLOBAL_TIMEOUT_MILLIS = 560_000;
    /** Ticks seguidos en la misma celda con camino: se reporta atasco. */
    private static final int STUCK_TICKS = 30;

    private final String name;
    private final String roomAction;
    /** Modo revancha (5º argumento): tras el MatchEnd pide otra vez y espera
     *  el nuevo MatchStart (no juega la segunda partida). */
    private final boolean rematchMode;
    private final DataOutputStream out;
    private final DataInputStream in;

    private volatile int myId = -1;
    private volatile int mySlot = -1;
    private volatile String roomCode = "?";
    private volatile Snapshot lastSnapshot;
    // No son final: en modo revancha se reemplaza matchStarted por un latch
    // nuevo para esperar el MatchStart de la segunda partida.
    private volatile CountDownLatch matchStarted = new CountDownLatch(1);
    private volatile CountDownLatch matchEnded = new CountDownLatch(1);
    private volatile boolean winnerSeen;
    private volatile long lastSeed = -1;
    private volatile int lastHost = -1;

    // Datos del mapa: los escribe el hilo lector al llegar el MatchStart;
    // después solo se leen.
    private volatile int cols;
    private volatile int rows;
    private volatile byte[] grid;
    private volatile int coreCol = -1;
    private volatile int coreRow = -1;
    private volatile List<int[]> zoneCells = List.of();

    private int sequence;
    private int lastDeposited = -1;
    private long lastShotAt;

    private BotAggro(String name, String roomAction, boolean rematchMode,
            DataOutputStream out, DataInputStream in) {
        this.name = name;
        this.roomAction = roomAction;
        this.rematchMode = rematchMode;
        this.out = out;
        this.in = in;
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 4 && args.length != 5) {
            System.err.println("uso: BotAggro <host> <port> <name> <quick|create> [rematch]");
            System.exit(2);
        }
        String host = args[0];
        int port = Integer.parseInt(args[1]);
        String name = args[2];
        String action = args[3];
        boolean rematch = args.length == 5 && args[4].equals("rematch");
        if (!action.equals("quick") && !action.equals("create")) {
            System.err.println("acción desconocida: " + action + " (quick|create)");
            System.exit(2);
        }
        Socket socket = new Socket(host, port);
        socket.setTcpNoDelay(true);
        BotAggro bot = new BotAggro(name, action, rematch,
                new DataOutputStream(socket.getOutputStream()),
                new DataInputStream(socket.getInputStream()));
        bot.run(socket);
    }

    private void run(Socket socket) throws Exception {
        Thread reader = new Thread(this::readLoop, "lector");
        reader.setDaemon(true);
        reader.start();
        send(new Hello(Protocol.VERSION, name, ""));

        // Keep-alive mientras espera la partida: el servidor cierra las
        // conexiones silenciosas a los idleTimeoutMillis (10 s, SO_TIMEOUT
        // en ClientSession). El cliente gráfico pinguea cada 2 s (NetSession);
        // el bot también — en el lobby la partida puede tardar decenas de
        // segundos en arrancar (espera a que los demás estén listos), y un
        // bot silencioso ahí recibía EOF (READER_END) antes del MatchStart.
        long esperaInicio = System.currentTimeMillis();
        while (System.currentTimeMillis() - esperaInicio < 90_000) {
            if (matchStarted.await(2, TimeUnit.SECONDS)) {
                break;
            }
            send(new Ping(System.currentTimeMillis()));
        }
        if (matchStarted.getCount() > 0) {
            print("TIMEOUT_MATCHSTART");
            System.exit(2);
        }
        long inicio = System.currentTimeMillis();
        long ultimoPing = 0;
        long ultimoLatido = 0;
        long ultimoEstado = 0;
        int ticks = 0;
        int mismaCelda = 0;
        int ultimaCelda = -1;
        int wpIndex = 0;
        int wpTargetCol = -1;
        int wpTargetRow = -1;

        while (System.currentTimeMillis() - inicio < GLOBAL_TIMEOUT_MILLIS) {
            if (matchEnded.await(TICK_MILLIS, TimeUnit.MILLISECONDS)) {
                break;
            }
            long ahora = System.currentTimeMillis();
            if (ahora - ultimoPing >= PING_MILLIS) {
                send(new Ping(ahora));
                ultimoPing = ahora;
            }
            Snapshot s = lastSnapshot;
            if (s == null) {
                sendMove(0);
                continue;
            }
            SnapshotHero me = heroById(s.heroes(), myId);
            if (me == null || !me.alive()) {
                // Muerto: la intención se queda en cero; el respawn lo avisa
                // el snapshot (alive=true de nuevo). Los depósitos se quedan.
                sendMove(0);
                wpIndex = 0;
                ticks++;
                continue;
            }
            double x = me.xTenths() / 10.0;
            double y = me.yTenths() / 10.0;
            int col = (int) Math.floor(x);
            int row = (int) Math.floor(y);
            if (col == ultimaCelda) {
                mismaCelda++;
            } else {
                mismaCelda = 0;
                ultimaCelda = col + row * cols;
            }

            dispararAna(s, x, y, ahora);

            // Estado de Ana cada 2 s: hp y posición para que el runbook
            // correlacione las capturas (viñeta A11, trail S6) y verifique que
            // Ana sigue viva. No interfiere con la simulación (solo lectura).
            if (ahora - ultimoEstado >= 2_000) {
                ultimoEstado = ahora;
                SnapshotHero ana = heroById(s.heroes(), ANA_ID);
                if (ana != null && ana.alive()) {
                    print("STATE hp=" + ana.hp()
                            + " x=" + fmt(ana.xTenths() / 10.0)
                            + " y=" + fmt(ana.yTenths() / 10.0));
                }
            }

            Target t = elegirObjetivo(s, me, x, y);
            if (t.col() != wpTargetCol || t.row() != wpTargetRow) {
                wpTargetCol = t.col();
                wpTargetRow = t.row();
                wpIndex = 0;
            }
            List<int[]> camino = bfs(col, row, t.col(), t.row());
            if (camino == null) {
                if (mismaCelda >= STUCK_TICKS && mismaCelda % STUCK_TICKS == 0) {
                    print("STUCK sin camino pos=(" + fmt(x) + "," + fmt(y) + ")");
                }
                sendMove(0);
                ticks++;
                continue;
            }
            double wpX;
            double wpY;
            if (wpIndex < camino.size()) {
                while (wpIndex < camino.size()
                        && dist(x, y, camino.get(wpIndex)[0] + 0.5,
                                camino.get(wpIndex)[1] + 0.5) < WAYPOINT_TOL) {
                    wpIndex++;
                }
                if (wpIndex < camino.size()) {
                    wpX = camino.get(wpIndex)[0] + 0.5;
                    wpY = camino.get(wpIndex)[1] + 0.5;
                } else {
                    wpX = t.exactX();
                    wpY = t.exactY();
                }
            } else {
                wpX = t.exactX();
                wpY = t.exactY();
            }
            sendMove(maskHacia(x, y, wpX, wpY));
            if (mismaCelda >= STUCK_TICKS && mismaCelda % STUCK_TICKS == 0) {
                print("STUCK pos=(" + fmt(x) + "," + fmt(y) + ") objetivo=" + t.kind());
            }
            ticks++;
            if (ahora - ultimoLatido >= 10_000) {
                int guards = s.guards() == null ? 0 : s.guards().size();
                print("HB t=" + (ahora - inicio) / 1000
                        + " pos=(" + fmt(x) + "," + fmt(y) + ")"
                        + " carried=" + me.carried()
                        + " dep=" + me.deposited()
                        + " guards=" + guards
                        + " objetivo=" + t.kind());
                ultimoLatido = ahora;
            }
        }

        if (winnerSeen) {
            if (rematchMode) {
                doRematch();
                return;
            }
            System.exit(0);
        }
        if (matchEnded.getCount() == 0) {
            // El stream terminó sin MatchEnd (el servidor se cayó).
            print("SIN_MATCHEND");
            System.exit(2);
        }
        print("TIMEOUT_BOT");
        System.exit(2);
    }

    /**
     * Revancha en vivo (runbook fase 7, RF/3.15): tras el {@code MatchEnd}
     * el bot pide revancha ({@code Rematch}) y espera el nuevo
     * {@code MatchStart} —el servidor arranca la cuenta cuando los tres la
     * piden, y {@code afterMatch} sortea una semilla nueva—. No juega la
     * segunda partida: el runbook solo verifica que arrancó (marca
     * {@code REVANCHA pedida} / {@code REVANCHAS ok seed=… host=…}, o
     * {@code TIMEOUT_REVANCHA} si no llega en 30 s).
     */
    private void doRematch() {
        // Latch nuevo ANTES de mandar el Rematch: el lector cuenta este
        // latch cuando llegue el segundo MatchStart (el viejo ya se quedó
        // en cero con la primera partida).
        matchStarted = new CountDownLatch(1);
        send(new Rematch());
        print("REVANCHA pedida");
        try {
            // Igual que al entrar: pinguear mientras espera (el servidor
            // cierra conexiones silenciosas a los 10 s).
            long espera = System.currentTimeMillis();
            boolean llego = false;
            while (System.currentTimeMillis() - espera < 30_000) {
                if (matchStarted.await(2, TimeUnit.SECONDS)) {
                    llego = true;
                    break;
                }
                send(new Ping(System.currentTimeMillis()));
            }
            if (!llego) {
                print("TIMEOUT_REVANCHA");
                System.exit(2);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            print("TIMEOUT_REVANCHA");
            System.exit(2);
        }
        print("REVANCHAS ok seed=" + lastSeed + " host=" + lastHost);
        System.exit(0);
    }

    // ------------------------------------------------------------------
    // Lógica de juego (idéntica a BotFase5)
    // ------------------------------------------------------------------

    /**
     * Objetivo del aggro: la celda de Ana (héroe {@link #ANA_ID}) para
     * perseguirla por BFS hasta tener línea de visión y disparar. Si Ana
     * está muerta o ausente, el bot espera en su sitio (no vaga por el
     * mapa: este bot no juega Extracción, solo agrea).
     */
    private Target elegirObjetivo(Snapshot s, SnapshotHero me, double x, double y) {
        int col = (int) Math.floor(x);
        int row = (int) Math.floor(y);
        SnapshotHero ana = heroById(s.heroes(), ANA_ID);
        if (ana == null || !ana.alive()) {
            return new Target(col, row, x, y, "espera(ana-muerta)");
        }
        double ax = ana.xTenths() / 10.0;
        double ay = ana.yTenths() / 10.0;
        return new Target((int) Math.floor(ax), (int) Math.floor(ay), ax, ay,
                "ana@" + fmt(dist(x, y, ax, ay)));
    }

    /**
     * Dispara a Ana (héroe {@link #ANA_ID}) si está viva, por encima del
     * umbral de parada y dentro de {@link #SHOOT_RANGE}. El aggro se detiene
     * en vida baja ({@link #STOP_HP_FRACTION}) para no matarla: así la viñeta
     * (A11) queda pintada de forma sostenida y el runbook la captura.
     * Direction tiene 8 orientaciones y el proyectil golpea al primer héroe
     * de su rayo (sin límite de alcance hasta muro), así que con línea de
     * visión el disparo conecta.
     */
    private void dispararAna(Snapshot s, double x, double y, long ahora) {
        if (ahora - lastShotAt < SHOOT_INTERVAL_MILLIS) {
            return;
        }
        SnapshotHero ana = heroById(s.heroes(), ANA_ID);
        if (ana == null || !ana.alive()) {
            return;
        }
        int maxHp = ana.heroClass() == null ? 90 : ana.heroClass().maxHp();
        double frac = ana.hp() / (double) Math.max(1, maxHp);
        if (frac <= STOP_HP_FRACTION) {
            return; // vida baja: dejar que la viñeta se quede pintada
        }
        double ax = ana.xTenths() / 10.0;
        double ay = ana.yTenths() / 10.0;
        if (dist(x, y, ax, ay) > SHOOT_RANGE) {
            return; // fuera de alcance: el pursue (BFS) lo acerca
        }
        lastShotAt = ahora;
        send(new ShootIntent(direccionHacia(ax - x, ay - y)));
        print("AGRO shot anaHp=" + ana.hp() + "/" + maxHp
                + " t=" + (System.currentTimeMillis() - INICIO_MS) / 1000);
    }

    /** BFS de 4 direcciones sobre celdas pisables (código 0). Null si no hay camino. */
    private List<int[]> bfs(int sc, int sr, int tc, int tr) {
        int c = cols;
        int r = rows;
        byte[] g = grid;
        if (c <= 0 || g == null || !pisable(tc, tr) || !pisable(sc, sr)) {
            return null;
        }
        if (sc == tc && sr == tr) {
            return List.of();
        }
        int[] prev = new int[c * r];
        java.util.Arrays.fill(prev, -2);
        Queue<Integer> cola = new ArrayDeque<>();
        prev[sc + sr * c] = -1;
        cola.add(sc + sr * c);
        while (!cola.isEmpty()) {
            int actual = cola.poll();
            int ac = actual % c;
            int ar = actual / c;
            int[][] vecinos = {{ac + 1, ar}, {ac - 1, ar}, {ac, ar + 1}, {ac, ar - 1}};
            for (int[] v : vecinos) {
                if (!pisable(v[0], v[1])) {
                    continue;
                }
                int idx = v[0] + v[1] * c;
                if (prev[idx] != -2) {
                    continue;
                }
                prev[idx] = actual;
                if (v[0] == tc && v[1] == tr) {
                    List<int[]> camino = new ArrayList<>();
                    int paso = idx;
                    while (paso != sc + sr * c) {
                        camino.add(new int[] {paso % c, paso / c});
                        paso = prev[paso];
                    }
                    java.util.Collections.reverse(camino);
                    return camino;
                }
                cola.add(idx);
            }
        }
        return null;
    }

    private boolean pisable(int col, int row) {
        return col >= 0 && col < cols && row >= 0 && row < rows
                && grid != null && grid[row * cols + col] == 0;
    }

    /** Bitmask de {@link MoveIntent} hacia el waypoint (NORTE = −y). */
    private int maskHacia(double x, double y, double wpX, double wpY) {
        double dx = wpX - x;
        double dy = wpY - y;
        int mask = 0;
        if (dx > 0.12) {
            mask |= MoveIntent.EAST_BIT;
        } else if (dx < -0.12) {
            mask |= MoveIntent.WEST_BIT;
        }
        if (dy > 0.12) {
            mask |= MoveIntent.SOUTH_BIT;
        } else if (dy < -0.12) {
            mask |= MoveIntent.NORTH_BIT;
        }
        return mask;
    }

    private static Direction direccionHacia(double dx, double dy) {
        Direction mejor = Direction.EAST;
        double mejorDot = Double.NEGATIVE_INFINITY;
        double norm = Math.hypot(dx, dy);
        if (norm < 1e-9) {
            return Direction.EAST;
        }
        dx /= norm;
        dy /= norm;
        for (Direction d : Direction.values()) {
            double dot = dx * d.dx() + dy * d.dy();
            if (dot > mejorDot) {
                mejorDot = dot;
                mejor = d;
            }
        }
        return mejor;
    }

    private static SnapshotHero heroById(List<SnapshotHero> heroes, int id) {
        for (SnapshotHero h : heroes) {
            if (h.id() == id) {
                return h;
            }
        }
        return null;
    }

    private static double dist(double x1, double y1, double x2, double y2) {
        return Math.hypot(x2 - x1, y2 - y1);
    }

    private static String fmt(double v) {
        return String.format("%.1f", v);
    }

    // ------------------------------------------------------------------
    // Red
    // ------------------------------------------------------------------

    private void readLoop() {
        try {
            Message msg;
            while ((msg = MessageCodec.read(in)) != null) {
                handle(msg);
            }
            print("READER_END stream-cerrado");
            matchEnded.countDown();
        } catch (Exception e) {
            print("READER_END " + e);
            matchEnded.countDown();
        }
    }

    private void handle(Message msg) {
        if (msg instanceof HelloAccepted accepted) {
            myId = accepted.yourId();
            print("ID=" + myId);
            // Multi-sala (F3 fase 7): el servidor no asigna sala; el bot la
            // pide. QuickPlay = la pública abierta más antigua con puesto o
            // crea una; create = CreateRoom(PUBLIC) explícita.
            if (roomAction.equals("create")) {
                send(new CreateRoom(RoomVisibility.PUBLIC));
                print("PEDIDO create");
            } else {
                send(QuickPlay.INSTANCE);
                print("PEDIDO quick");
            }
        } else if (msg instanceof RoomJoined joined) {
            mySlot = joined.slot();
            roomCode = joined.code();
            print("SALA code=" + roomCode + " slot=" + mySlot);
            // Ya con sala: elegir clase y listarse (la partida arranca
            // cuando las 3 plazas están llenas y listas, Room.allReady).
            send(new ChooseClass(HeroClass.SHOOTER));
            send(new ReadyToggle(true));
            print("LISTO");
        } else if (msg instanceof MatchStart start) {
            prepararMapa(start);
            matchStarted.countDown();
        } else if (msg instanceof Snapshot snapshot) {
            lastSnapshot = snapshot;
            rastrearDepositos(snapshot);
        } else if (msg instanceof GameEventMsg evento) {
            if (evento.kind() == EventKind.COUNTDOWN_STARTED) {
                print("EVENTO COUNTDOWN leader=" + evento.heroId());
            } else if (evento.kind() == EventKind.COUNTDOWN_CANCELLED) {
                print("EVENTO CANCELADA stealer=" + evento.heroId());
            } else {
                // DoD F3: evidencia de que la partida ocurre — cristales,
                // bonus, guardias, daño… El runbook cuenta estas marcas.
                print("EV " + evento.kind() + " hero=" + evento.heroId()
                        + " t=" + (System.currentTimeMillis() - INICIO_MS) / 1000);
            }
        } else if (msg instanceof MatchEnd end) {
            winnerSeen = true;
            StringBuilder sb = new StringBuilder("MATCHEND room=" + roomCode
                    + " winner=" + end.winnerId() + " ids=");
            for (MatchEnd.PlayerResult r : end.results()) {
                sb.append(r.playerId()).append(',');
            }
            print(sb.toString());
            matchEnded.countDown();
        } else if (msg instanceof ErrorMsg error) {
            // Sin sala no hay partida que jugar (SALA_LLENA, SALA_NO_EXISTE,
            // SERVIDOR_LLENO…): el runbook debe enterarse y fallar.
            print("ERROREMSG code=" + error.code());
            System.exit(2);
        }
        // RoomUpdate/Pong/otros: ignorados (el bot solo juega).
    }

    private void prepararMapa(MatchStart start) {
        cols = start.cols();
        rows = start.rows();
        grid = start.grid().clone();
        coreCol = start.core().col();
        coreRow = start.core().row();
        lastSeed = start.seed();
        lastHost = start.hostId();
        List<int[]> zona = new ArrayList<>();
        if (mySlot >= 0 && mySlot < start.zonas().size()) {
            for (MatchStart.Cell c : start.zonas().get(mySlot)) {
                zona.add(new int[] {c.col(), c.row()});
            }
        }
        zoneCells = zona;
        print("MATCHSTART seed=" + start.seed() + " host=" + start.hostId()
                + " cols=" + cols + " rows=" + rows
                + " core=(" + coreCol + "," + coreRow + ") zona=" + zona.size() + " celdas");
    }

    private void rastrearDepositos(Snapshot snapshot) {
        SnapshotHero me = heroById(snapshot.heroes(), myId);
        if (me == null) {
            return;
        }
        if (me.deposited() != lastDeposited) {
            lastDeposited = me.deposited();
            print("DEPOSITADO=" + me.deposited() + " t=" + snapshot.tick());
        }
    }

    private void sendMove(int mask) {
        send(new MoveIntent(mask, sequence++));
    }

    private synchronized void send(Message message) {
        try {
            MessageCodec.write(message, out);
            out.flush();
        } catch (Exception e) {
            print("SEND_ERROR " + e);
        }
    }

    private synchronized void print(String linea) {
        System.out.println(linea);
        System.out.flush();
    }

    private record Target(int col, int row, double exactX, double exactY, String kind) {
    }
}