import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.model.Direction;
import ve.ucab.crystalheist.net.ChooseClass;
import ve.ucab.crystalheist.net.CreateRoom;
import ve.ucab.crystalheist.net.DashIntent;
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
import ve.ucab.crystalheist.net.SetMatchOptions;
import ve.ucab.crystalheist.net.ShootIntent;
import ve.ucab.crystalheist.net.Snapshot;
import ve.ucab.crystalheist.net.Snapshot.SnapshotCrystal;
import ve.ucab.crystalheist.net.Snapshot.SnapshotGuard;
import ve.ucab.crystalheist.net.Snapshot.SnapshotHero;
import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.Mutator;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.Socket;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Bot de prueba del DoD de F3 (PROMPT-F3 §Fase 8, plan 03: «una partida
 * completa de Extracción con 3 jugadores, guardias, bonus y pantalla de
 * ganador»): juega la Extracción por socket real (mismo protocolo que el
 * cliente gráfico, VERSION 5) eligiendo sala con {@code QuickPlay},
 * mientras el runbook observa a Ana (cliente gráfico en Xvfb), comprueba
 * los píxeles de la partida (guardias, bonus, cristales) y la pantalla de
 * ganador, y cuenta las marcas de eventos de este bot como evidencia
 * servidor-lado de que la partida ocurre.
 *
 * <p>Diferencia con {@code BotFase7} (fase 7): además de las marcas de
 * siempre, registra TODOS los {@code GameEventMsg} que recibe como
 * {@code EV <KIND> hero=… t=…} (CRYSTAL_PICKED, BONUS_SPAWNED,
 * GUARD_ALERTED, HERO_DAMAGED…) — el runbook las cuenta para verificar
 * cristales, bonus y guardias sin depender de la suerte visual. La lógica
 * de juego (BFS a cristales, depósito, disparo a guardias) es la misma.</p>
 *
 * <p>Interruptores de runbook (propiedades JVM, todas opcionales):
 * {@code -Dbot.big=true} y {@code -Dbot.dash=true} encienden bigCrystal
 * (bit 4) y dash (bit 8) vía {@code SetMatchOptions} —solo el anfitrión,
 * acción {@code create}— e imprimen {@code OPCIONES big=… dash=…};
 * {@code -Dbot.dashplay=true} manda un {@link DashIntent} cada 5 s
 * durante la partida (M9: el servidor responde con {@code DASH_USED} si
 * el cooldown venció). Los premios de cierre (M8) se imprimen como
 * {@code PREMIOS hero=código …} al llegar {@code AWARDS_COMPUTED}.
 * F4 fase 9 (M6/M7): {@code -Dbot.barrels=true} y {@code -Dbot.gvar=true}
 * encienden barrels (bit 6) y guardVariety (bit 7) en el mismo
 * {@code SetMatchOptions} (anfitrión); {@code -Dbot.barrelplay=true}
 * (todos los bots) hace que el bot cace barriles —ignora cristales y
 * zonas, va al barril más cercano y le dispara— y, tras la primera
 * detonación confirmada, espera en el Núcleo. Así nadie deposita, la
 * partida no termina antes de los 180 s y el sabueso (M7) siempre es
 * observable en vivo. El valor {@code once} (F4 fase 10) caza un solo
 * barril y luego vuelve al juego normal: la partida sí termina (el video
 * {@code demo-f4-video} necesita el MatchEnd y los premios). El anfitrión
 * puede además encender un mutador con {@code -Dbot.mutator=FRENESI}
 * (F4 fase 10, video: el lobby muestra el mutador y se juega con él).</p>
 *
 * <p>Marcas que lee el runbook (una por línea, con flush):
 * {@code ID=n}, {@code PEDIDO quick}, {@code SALA code=… slot=…},
 * {@code OPCIONES big=… dash=… barrels=… gvar=…},
 * {@code LISTO}, {@code MATCHSTART seed=… host=… …},
 * {@code DEPOSITADO=n}, {@code EV <KIND> hero=… t=…},
 * {@code EVENTO COUNTDOWN leader=…}, {@code PREMIOS hero=código …},
 * {@code MATCHEND room=CODE winner=… ids=…}, {@code HB … guards=N …}
 * (latido cada 10 s con el nº de guardias del snapshot),
 * {@code ERROREMSG code=…} (sale con código 2), {@code TIMEOUT_BOT},
 * {@code READER_END …}, {@code SIN_MATCHEND}.</p>
 *
 * <p>Marcas extra de F4 fase 9 (M6/M7): {@code CAMS n=… t=…} (primer
 * snapshot con cámaras — M7), {@code SABUESO id=… hp=… t=…} (una por
 * unidad: aparece un guardia kind=1 en el snapshot — M7, a los 180 s),
 * {@code BARREL_SHOT col=… row=… d=… t=…} (disparo a un barril — M6) y
 * {@code EV BARREL_EXPLODED col=… row=… t=…} (detonación difundida por
 * el servidor — M6). El {@code HB} lleva además {@code cams=N ang0=A}
 * (cámaras del snapshot y ángulo del cono de la primera en décimas de
 * grado: entre dos latidos debe cambiar — gira a 60°/s) y
 * {@code sab=K} (guardias kind=1 vivos).</p>
 *
 * <p>No es código de producción: vive en {@code docs/runbooks} y se
 * compila contra {@code core/target/classes}, igual que BotFase5/7. Sin
 * libGDX, sin Swing.</p>
 *
 * <p>Uso: {@code java -cp core/target/classes:<work> BotDod <host>
 * <port> <name> <quick|create>}.</p>
 */
public final class BotDod {

    /** Momento de arranque del bot: marca temporal de los EV (DoD F3). */
    private static final long INICIO_MS = System.currentTimeMillis();

    /** Tick de lógica: 100 ms (10 intenciones/s; el límite son 60 msg/s). */
    private static final long TICK_MILLIS = 100;
    private static final long PING_MILLIS = 2_000;
    private static final long SHOOT_INTERVAL_MILLIS = 350;
    /** Intervalo de esquiva del bot con {@code -Dbot.dashplay} (M9): el
     *  cooldown del dash son 4 s, así cada envío tiene probabilidad alta
     *  de ejecutar (el servidor manda DASH_USED solo cuando pasa). */
    private static final long DASH_PLAY_INTERVAL_MILLIS = 5_000;
    /** Con un cristal a esta distancia o menos, el bot lo recoge antes de depositar. */
    private static final double GREED_RADIUS = 2.5;
    /** Distancia a la que el bot dispara a un guardia (celdas). */
    private static final double SHOOT_RANGE = 4.5;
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
    /**
     * Ids de cristales mayores ya reportados (F4 M5, runbook fase 7): la
     * marca {@code MAYOR id=… t=…} sale una sola vez por cristal. Solo lo
     * usa el bot con {@code -Dbot.big} (el anfitrión enciende bigCrystal en
     * {@code SetMatchOptions} antes de listarse).
     */
    private final Set<Integer> mayoresReportados = new HashSet<>();

    /**
     * Caza-barriles (F4 fase 9, {@code -Dbot.barrelplay}): el bot ignora
     * cristales y zonas, va al barril más cercano y le dispara; tras la
     * primera detonación confirmada espera en el Núcleo. Así nadie
     * deposita, la partida no termina antes de los 180 s y el sabueso
     * (M7) siempre es observable en vivo.
     *
     * <p>Valor {@code once} (F4 fase 10, runbook {@code demo-f4-video}):
     * el bot caza UN barril y, confirmada la detonación, vuelve al juego
     * normal (cristales y depósitos). Así la partida sí termina (el video
     * necesita el {@code MatchEnd} y la pantalla de premios) y aun así hay
     * una detonación M6 garantizada en los primeros segundos.</p>
     */
    private static final String BARREL_PLAY_MODE =
            System.getProperty("bot.barrelplay", "");
    private static final boolean BARREL_PLAY = !BARREL_PLAY_MODE.isEmpty();
    /** {@code once}: tras la detonación el bot deja de esperar y deposita. */
    private static final boolean BARREL_PLAY_ONCE = "once".equals(BARREL_PLAY_MODE);
    /** {@code true} cuando ya llegó un {@code BARREL_EXPLODED} (lo escribe
     *  el hilo lector; el bucle de juego solo lee): el bot deja de cazar. */
    private volatile boolean barrilDetonado;
    /** Ids de sabuesos ya reportados (la marca {@code SABUESO} sale una
     *  sola vez por unidad; solo lo toca el hilo lector). */
    private final Set<Integer> sabuesosVistos = new HashSet<>();
    /** La marca {@code CAMS} solo sale una vez (solo lo toca el hilo
     *  lector). */
    private boolean camsReportadas;

    private BotDod(String name, String roomAction, boolean rematchMode,
            DataOutputStream out, DataInputStream in) {
        this.name = name;
        this.roomAction = roomAction;
        this.rematchMode = rematchMode;
        this.out = out;
        this.in = in;
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 4 && args.length != 5) {
            System.err.println("uso: BotDod <host> <port> <name> <quick|create> [rematch]");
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
        BotDod bot = new BotDod(name, action, rematch,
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
        long ultimoDash = 0;
        boolean dashPlay = Boolean.getBoolean("bot.dashplay");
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
            // M9 (runbook fase 8): con -Dbot.dashplay el bot esquiva cada
            // 5 s; el servidor valida (interruptor, clase, cooldown) y
            // responde con DASH_USED — evidencia en vivo de la esquiva.
            if (dashPlay && ahora - ultimoDash >= DASH_PLAY_INTERVAL_MILLIS) {
                send(new DashIntent());
                ultimoDash = ahora;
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

            // F4 fase 9: mientras se caza el primer barril solo se dispara
            // a él (los guardias quedan para después de la detonación).
            if (BARREL_PLAY && !barrilDetonado) {
                dispararSiHayBarrilCerca(x, y, ahora);
            } else {
                dispararSiHayGuardiaCerca(s, x, y, ahora);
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
                // F4 fase 9 (M7): cámaras del snapshot, ángulo del cono de
                // la primera (décimas de grado; entre latidos debe cambiar —
                // gira a 60°/s) y guardias sabueso vivos.
                int cams = s.cameras() == null ? 0 : s.cameras().size();
                int ang0 = cams > 0 ? s.cameras().get(0).angleTenths() : -1;
                int sab = 0;
                if (s.guards() != null) {
                    for (SnapshotGuard g : s.guards()) {
                        if (g.kind() == 1) {
                            sab++;
                        }
                    }
                }
                print("HB t=" + (ahora - inicio) / 1000
                        + " pos=(" + fmt(x) + "," + fmt(y) + ")"
                        + " carried=" + me.carried()
                        + " dep=" + me.deposited()
                        + " guards=" + guards
                        + " cams=" + cams + " ang0=" + ang0
                        + " sab=" + sab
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

    /** Cristal suelto más cercano, núcleo (espera) o zona propia (depósito). */
    private Target elegirObjetivo(Snapshot s, SnapshotHero me, double x, double y) {
        // F4 fase 9 (M6): con -Dbot.barrelplay el bot caza barriles y jams
        // toca cristales ni zonas — así nadie deposita, la partida corre
        // hasta los 180 s y el sabueso (M7) es siempre observable. Tras la
        // primera detonación confirmada espera en el Núcleo. Con el valor
        // "once" (F4 fase 10) vuelve al juego normal tras detonar: la
        // partida sí termina y el video tiene MatchEnd y premios.
        if (BARREL_PLAY) {
            if (!barrilDetonado) {
                Target barril = objetivoBarril(x, y);
                if (barril != null) {
                    return barril;
                }
            } else if (!BARREL_PLAY_ONCE && coreCol >= 0) {
                return new Target(coreCol, coreRow, coreCol + 0.5, coreRow + 0.5,
                        "núcleo(espera)");
            }
        }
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

    /**
     * Celda pisable más cercana a un barril (código 4 del grid, V9): el bot
     * la usa como waypoint para dispararle de cerca. Null si no hay ningún
     * barril con al menos un vecino pisable (o el grid aún no llegó).
     */
    private Target objetivoBarril(double x, double y) {
        byte[] g = grid;
        if (g == null) {
            return null;
        }
        int bestC = -1;
        int bestR = -1;
        double bestD = Double.MAX_VALUE;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                if (g[row * cols + col] != 4) { // 4 = código de barril (V9)
                    continue;
                }
                int[][] vecinos = {
                        {col - 1, row}, {col + 1, row}, {col, row - 1}, {col, row + 1}};
                for (int[] v : vecinos) {
                    if (pisable(v[0], v[1])) {
                        double d = dist(x, y, v[0] + 0.5, v[1] + 0.5);
                        if (d < bestD) {
                            bestD = d;
                            bestC = v[0];
                            bestR = v[1];
                        }
                    }
                }
            }
        }
        if (bestC < 0) {
            return null;
        }
        return new Target(bestC, bestR, bestC + 0.5, bestR + 0.5,
                "barril@" + fmt(bestD));
    }

    /**
     * Dispara al barril (código 4) más cercano dentro de
     * {@link #SHOOT_RANGE} —solo con {@code -Dbot.barrelplay} y antes de la
     * primera detonación confirmada. Si el proyectil choca antes (muro o
     * bloque en medio) no hay daño y el bot reintenta en el siguiente
     * ciclo; la detonación real la confirma el evento BARREL_EXPLODED del
     * servidor ({@code barrilDetonado}).
     */
    private void dispararSiHayBarrilCerca(double x, double y, long ahora) {
        if (ahora - lastShotAt < SHOOT_INTERVAL_MILLIS || grid == null) {
            return;
        }
        int bestC = -1;
        int bestR = -1;
        double bd = Double.MAX_VALUE;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                if (grid[row * cols + col] != 4) {
                    continue;
                }
                double d = dist(x, y, col + 0.5, row + 0.5);
                if (d <= SHOOT_RANGE && d < bd) {
                    bd = d;
                    bestC = col;
                    bestR = row;
                }
            }
        }
        if (bestC < 0) {
            return;
        }
        lastShotAt = ahora;
        print("BARREL_SHOT col=" + bestC + " row=" + bestR + " d=" + fmt(bd)
                + " t=" + (System.currentTimeMillis() - INICIO_MS) / 1000);
        send(new ShootIntent(direccionHacia(bestC + 0.5 - x, bestR + 0.5 - y)));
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
            // F4 runbooks fase 7/8/9: con -Dbot.big, -Dbot.dash,
            // -Dbot.barrels y/o -Dbot.gvar y siendo el anfitrión (acción
            // create) se encienden bigCrystal (bit 4), dash (bit 8),
            // barrels (bit 6) y guardVariety (bit 7) vía SetMatchOptions
            // ANTES de listarse — el servidor procesa la cola en orden, así
            // la opción llega antes del arranque (Room.allReady). El resto
            // de interruptores queda como Features.DEFAULT. OJO: hace falta
            // el =true — Boolean.getBoolean parsea el valor de la propiedad
            // y -Dbot.big a secas lo deja como cadena vacía (false).
            boolean big = Boolean.getBoolean("bot.big");
            boolean dash = Boolean.getBoolean("bot.dash");
            boolean barrels = Boolean.getBoolean("bot.barrels");
            boolean gvar = Boolean.getBoolean("bot.gvar");
            // F4 fase 10 (runbook video demo-f4-video): -Dbot.mutator=NOMBRE
            // (FRENESI, TURBO, PLOMO, OIDO_FINE, APAGON) enciende el mutador
            // del anfitrión; un nombre desconocido cae a NONE (defensivo:
            // una marca mal escrita no debe tumbar la corrida).
            Mutator mutator = Mutator.NONE;
            String mutatorName = System.getProperty("bot.mutator", "");
            if (!mutatorName.isEmpty()) {
                try {
                    mutator = Mutator.valueOf(mutatorName);
                } catch (IllegalArgumentException e) {
                    print("MUTATOR_DESCONOCIDO nombre=" + mutatorName);
                }
            }
            if ((big || dash || barrels || gvar || mutator != Mutator.NONE)
                    && roomAction.equals("create")) {
                send(new SetMatchOptions(
                        new Features(true, true, true, true, big, barrels, gvar, true, dash),
                        mutator));
                print("OPCIONES big=" + big + " dash=" + dash
                        + " barrels=" + barrels + " gvar=" + gvar
                        + " mut=" + mutator);
            }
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
            rastrearVariante(snapshot);
        } else if (msg instanceof GameEventMsg evento) {
            if (evento.kind() == EventKind.COUNTDOWN_STARTED) {
                print("EVENTO COUNTDOWN leader=" + evento.heroId());
            } else if (evento.kind() == EventKind.COUNTDOWN_CANCELLED) {
                print("EVENTO CANCELADA stealer=" + evento.heroId());
            } else if (evento.kind() == EventKind.AWARDS_COMPUTED
                    && evento.awards() != null) {
                // F4 M8 (runbook fase 8): los premios viajan justo antes
                // del MatchEnd (mismo broadcaster, orden TCP). Se reportan
                // como «PREMIOS heroId=códigoTítulo …»: código 0..5 del
                // apéndice del doc 16 §M8 (AwardTitle).
                StringBuilder sb = new StringBuilder("PREMIOS");
                for (GameEventMsg.Award a : evento.awards()) {
                    sb.append(' ').append(a.heroId()).append('=')
                            .append(a.titleCode());
                }
                print(sb + " t=" + (System.currentTimeMillis() - INICIO_MS) / 1000);
            } else if (evento.kind() == EventKind.BARREL_EXPLODED) {
                // F4 M6 (runbook fase 9): primera detonación confirmada por
                // el servidor — el bot deja de cazar barriles y espera en el
                // Núcleo (la partida sigue viva para el sabueso de 180 s).
                barrilDetonado = true;
                print("EV " + evento.kind() + " col=" + evento.col()
                        + " row=" + evento.row()
                        + " t=" + (System.currentTimeMillis() - INICIO_MS) / 1000);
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
        // F4 M5 (runbook fase 7): cada cristal mayor (kind=3, vale 3) que
        // aparece en el snapshot se reporta una sola vez — evidencia en vivo
        // de que la sobrecarga soltó el cristal grande.
        for (SnapshotCrystal c : snapshot.crystals()) {
            if (c.kind() == Crystal.KIND_MAYOR && mayoresReportados.add(c.id())) {
                print("MAYOR id=" + c.id() + " carrier=" + c.carrierId()
                        + " t=" + (System.currentTimeMillis() - INICIO_MS) / 1000);
            }
        }
        SnapshotHero me = heroById(snapshot.heroes(), myId);
        if (me == null) {
            return;
        }
        if (me.deposited() != lastDeposited) {
            lastDeposited = me.deposited();
            print("DEPOSITADO=" + me.deposited() + " t=" + snapshot.tick());
        }
    }

    /**
     * F4 fase 9 (M7): marcas de cámaras y sabuesos. {@code CAMS} sale una
     * sola vez (el primer snapshot que las trae: las cámaras nacen con la
     * partida cuando guardVariety está prendido) y {@code SABUESO} una vez
     * por unidad (guardia kind=1; entran por scaleGuards a los 180 s).
     * Solo lo llama el hilo lector.
     */
    private void rastrearVariante(Snapshot snapshot) {
        if (!camsReportadas && snapshot.cameras() != null
                && !snapshot.cameras().isEmpty()) {
            camsReportadas = true;
            print("CAMS n=" + snapshot.cameras().size()
                    + " t=" + (System.currentTimeMillis() - INICIO_MS) / 1000);
        }
        if (snapshot.guards() != null) {
            for (SnapshotGuard g : snapshot.guards()) {
                if (g.kind() == 1 && sabuesosVistos.add(g.id())) {
                    print("SABUESO id=" + g.id() + " hp=" + g.hp()
                            + " t=" + (System.currentTimeMillis() - INICIO_MS) / 1000);
                }
            }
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