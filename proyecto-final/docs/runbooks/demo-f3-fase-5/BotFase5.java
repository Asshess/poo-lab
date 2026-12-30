import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.model.Direction;
import ve.ucab.crystalheist.net.ChooseClass;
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
import ve.ucab.crystalheist.net.ReadyToggle;
import ve.ucab.crystalheist.net.RoomJoined;
import ve.ucab.crystalheist.net.ShootIntent;
import ve.ucab.crystalheist.net.Snapshot;
import ve.ucab.crystalheist.net.Snapshot.SnapshotCrystal;
import ve.ucab.crystalheist.net.Snapshot.SnapshotGuard;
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
 * Bot sonda headless para el recorrido vivo del runbook de F3 fase 5
 * (PROMPT-F3 §Fase 5, RF-21/22): juega la Extracción por socket real
 * (mismo protocolo que el cliente gráfico) mientras el runbook observa a
 * Ana y comprueba los píxeles del banner y de la pantalla de ganador.
 *
 * <p>Secuencia: {@code Hello} → sala asignada automáticamente → elige
 * SHOOTER → {@code ReadyToggle(true)} (la partida arranca cuando las 3
 * plazas están listas) → al llegar el {@code MatchStart} juega solo:
 * BFS sobre la cuadrícula hasta el cristal suelto más cercano, lo recoge
 * por contacto, deposita en su Zona de Escape y repite hasta
 * {@code CRYSTALS_TO_WIN}. Dispara a los guardias que tiene cerca (el
 * SHOOTER va a 4.5 celdas/s, más rápido que la persecución del guardia:
 * puede escapar). Cuando alguien deposita 10 el servidor declara la
 * cuenta final; al terminarla (o agotarse el tiempo) manda el
 * {@code MatchEnd} y el bot imprime el ganador con sus stats y sale.</p>
 *
 * <p>Marcas que lee el runbook (una por línea, con flush):
 * {@code ID=n}, {@code SALA code=… slot=…}, {@code LISTO},
 * {@code MATCHSTART …}, {@code DEPOSITADO=n}, {@code LLEGÓ_10},
 * {@code EVENTO COUNTDOWN leader=…}, {@code EVENTO CANCELADA stealer=…},
 * {@code MATCHEND winner=…}, {@code HB …} (latido cada 10 s),
 * {@code ERROREMSG code=…}, {@code TIMEOUT_BOT}, {@code READER_END …},
 * {@code SIN_MATCHEND}.</p>
 *
 * <p>No es código de producción: vive en {@code docs/runbooks} y se
 * compila contra {@code core/target/classes}, igual que GenSpawns y
 * PlanFase4. Sin libGDX, sin Swing.</p>
 *
 * <p>Uso: {@code java -cp core/target/classes:<work> BotFase5 <host>
 * <port> <name>}.</p>
 */
public final class BotFase5 {

    /** Tick de lógica: 100 ms (10 intenciones/s; el límite son 60 msg/s). */
    private static final long TICK_MILLIS = 100;
    private static final long PING_MILLIS = 2_000;
    private static final long SHOOT_INTERVAL_MILLIS = 350;
    /** Con un cristal a esta distancia o menos, el bot lo recoge antes de depositar. */
    private static final double GREED_RADIUS = 2.5;
    /** Distancia a la que el bot dispara a un guardia (celdas). */
    private static final double SHOOT_RANGE = 4.5;
    /** Al acercarse a un waypoint a menos de esto (celdas), pasa al siguiente. */
    private static final double WAYPOINT_TOL = 0.3;
    private static final long GLOBAL_TIMEOUT_MILLIS = 420_000;
    /** Ticks seguidos en la misma celda con camino: se reporta atasco. */
    private static final int STUCK_TICKS = 30;

    private final String name;
    private final DataOutputStream out;
    private final DataInputStream in;

    private volatile int myId = -1;
    private volatile int mySlot = -1;
    private volatile Snapshot lastSnapshot;
    private final CountDownLatch matchStarted = new CountDownLatch(1);
    private final CountDownLatch matchEnded = new CountDownLatch(1);
    private volatile boolean winnerSeen;
    private volatile boolean llegoDiez;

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

    private BotFase5(String name, DataOutputStream out, DataInputStream in) {
        this.name = name;
        this.out = out;
        this.in = in;
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 3) {
            System.err.println("uso: BotFase5 <host> <port> <name>");
            System.exit(2);
        }
        String host = args[0];
        int port = Integer.parseInt(args[1]);
        String name = args[2];
        Socket socket = new Socket(host, port);
        socket.setTcpNoDelay(true);
        BotFase5 bot = new BotFase5(name,
                new DataOutputStream(socket.getOutputStream()),
                new DataInputStream(socket.getInputStream()));
        bot.run(socket);
    }

    private void run(Socket socket) throws Exception {
        Thread reader = new Thread(this::readLoop, "lector");
        reader.setDaemon(true);
        reader.start();
        send(new Hello(Protocol.VERSION, name, ""));

        if (!matchStarted.await(30, TimeUnit.SECONDS)) {
            print("TIMEOUT_MATCHSTART");
            System.exit(2);
        }
        long inicio = System.currentTimeMillis();
        long ultimoPing = 0;
        long ultimoLatido = 0;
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

            dispararSiHayGuardiaCerca(s, x, y, ahora);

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

    // ------------------------------------------------------------------
    // Lógica de juego
    // ------------------------------------------------------------------

    /** Cristal suelto más cercano, núcleo (espera) o zona propia (depósito). */
    private Target elegirObjetivo(Snapshot s, SnapshotHero me, double x, double y) {
        int col = (int) Math.floor(x);
        int row = (int) Math.floor(y);
        int bestCol = -1;
        int bestRow = -1;
        double bestX = 0;
        double bestY = 0;
        double bestD = Double.MAX_VALUE;
        if (s.crystals() != null) {
            for (SnapshotCrystal c : s.crystals()) {
                if (c.carrierId() != Crystal.LOOSE) {
                    continue;
                }
                double cx = c.xTenths() / 10.0;
                double cy = c.yTenths() / 10.0;
                double d = dist(x, y, cx, cy);
                if (d < bestD) {
                    bestD = d;
                    bestCol = (int) Math.floor(cx);
                    bestRow = (int) Math.floor(cy);
                    bestX = cx;
                    bestY = cy;
                }
            }
        }
        if (me.carried() == 0) {
            if (bestCol >= 0) {
                return new Target(bestCol, bestRow, bestX, bestY,
                        "cristal@" + fmt(bestD));
            }
            if (coreCol >= 0) {
                return new Target(coreCol, coreRow, coreCol + 0.5, coreRow + 0.5,
                        "núcleo(espera)");
            }
            return new Target(col, row, x, y, "espera");
        }
        if (bestCol >= 0 && bestD <= GREED_RADIUS) {
            return new Target(bestCol, bestRow, bestX, bestY, "cristal@cercano");
        }
        // Depósito: la celda de la zona propia más cercana.
        int zc = -1;
        int zr = -1;
        double zd = Double.MAX_VALUE;
        for (int[] celda : zoneCells) {
            double d = dist(x, y, celda[0] + 0.5, celda[1] + 0.5);
            if (d < zd) {
                zd = d;
                zc = celda[0];
                zr = celda[1];
            }
        }
        if (zc >= 0) {
            return new Target(zc, zr, zc + 0.5, zr + 0.5, "zona@" + fmt(zd));
        }
        return new Target(col, row, x, y, "espera");
    }

    /** Dispara al guardia más cercano dentro de {@link #SHOOT_RANGE}. */
    private void dispararSiHayGuardiaCerca(Snapshot s, double x, double y, long ahora) {
        if (ahora - lastShotAt < SHOOT_INTERVAL_MILLIS || s.guards() == null) {
            return;
        }
        SnapshotGuard cerca = null;
        double cd = Double.MAX_VALUE;
        for (SnapshotGuard g : s.guards()) {
            double d = dist(x, y, g.xTenths() / 10.0, g.yTenths() / 10.0);
            if (d <= SHOOT_RANGE && d < cd) {
                cd = d;
                cerca = g;
            }
        }
        if (cerca == null) {
            return;
        }
        lastShotAt = ahora;
        send(new ShootIntent(direccionHacia(
                cerca.xTenths() / 10.0 - x, cerca.yTenths() / 10.0 - y)));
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
            send(new ChooseClass(HeroClass.SHOOTER));
            send(new ReadyToggle(true));
            print("LISTO");
        } else if (msg instanceof RoomJoined joined) {
            mySlot = joined.slot();
            print("SALA code=" + joined.code() + " slot=" + mySlot);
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
            }
        } else if (msg instanceof MatchEnd end) {
            winnerSeen = true;
            StringBuilder sb = new StringBuilder("MATCHEND winner=" + end.winnerId());
            for (MatchEnd.PlayerResult r : end.results()) {
                sb.append(' ').append(r.playerId()).append(':')
                        .append(r.kills()).append(':').append(r.crystals());
            }
            print(sb.toString());
            matchEnded.countDown();
        } else if (msg instanceof ErrorMsg error) {
            print("ERROREMSG code=" + error.code());
        }
        // RoomUpdate/Pong/otros: ignorados (el bot solo juega).
    }

    private void prepararMapa(MatchStart start) {
        cols = start.cols();
        rows = start.rows();
        grid = start.grid().clone();
        coreCol = start.core().col();
        coreRow = start.core().row();
        List<int[]> zona = new ArrayList<>();
        if (mySlot >= 0 && mySlot < start.zonas().size()) {
            for (MatchStart.Cell c : start.zonas().get(mySlot)) {
                zona.add(new int[] {c.col(), c.row()});
            }
        }
        zoneCells = zona;
        print("MATCHSTART seed=" + start.seed() + " cols=" + cols + " rows=" + rows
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
        if (me.deposited() >= 10 && !llegoDiez) {
            llegoDiez = true;
            print("LLEGÓ_10 t=" + snapshot.tick());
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