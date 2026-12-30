package ve.ucab.crystalheist.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.map.DestructibleBlock;
import ve.ucab.crystalheist.map.ExplosiveBarrel;
import ve.ucab.crystalheist.map.FixedMapGenerator;
import ve.ucab.crystalheist.map.GeneratedMap;
import ve.ucab.crystalheist.map.RuleBasedMapGenerator;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Direction;
import ve.ucab.crystalheist.net.ChooseClass;
import ve.ucab.crystalheist.net.ConfigureMatch;
import ve.ucab.crystalheist.net.ErrorCode;
import ve.ucab.crystalheist.net.ErrorMsg;
import ve.ucab.crystalheist.net.EventKind;
import ve.ucab.crystalheist.net.GameEventMsg;
import ve.ucab.crystalheist.net.GameMode;
import ve.ucab.crystalheist.net.Hello;
import ve.ucab.crystalheist.net.HeroState;
import ve.ucab.crystalheist.net.MapStyle;
import ve.ucab.crystalheist.net.MatchStart;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.MessageType;
import ve.ucab.crystalheist.net.MoveIntent;
import ve.ucab.crystalheist.net.Ping;
import ve.ucab.crystalheist.net.Pong;
import ve.ucab.crystalheist.net.Protocol;
import ve.ucab.crystalheist.net.ReadyToggle;
import ve.ucab.crystalheist.net.RoomJoined;
import ve.ucab.crystalheist.net.RoomState;
import ve.ucab.crystalheist.net.RoomUpdate;
import ve.ucab.crystalheist.net.Snapshot;
import ve.ucab.crystalheist.net.ShootIntent;
import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.GameConfig;
import ve.ucab.crystalheist.rules.Mutator;
import ve.ucab.crystalheist.util.SystemClock;
import org.junit.jupiter.api.Test;

/**
 * Tests de integración de la fase 2 de {@code docs/PROMPT-F2.md} (puntos
 * (b)–(h) de su lista de tests): {@link GameServer} real sobre un puerto
 * aleatorio y clientes reales de sockets ({@link FakeClient}). El punto (a)
 * (determinismo del game loop con reloj inyectado) vive en
 * {@link GameLoopTest}.
 *
 * <p>El mapa por defecto lo genera {@code RuleBasedMapGenerator} (fase 4).
 * El test de partida completa inyecta {@link FixedMapGenerator} para tener
 * geometría conocida ({@code vault01}: spawns en (15,1), (3,9) y (27,9);
 * desde (3.5, 9.5) una bala hacia el ESTE recorre la fila 9 y llega al
 * héroe de (27.5, 9.5) a los ~1.2 s). El test
 * {@link #elServidorGeneraElMapaProceduralAnunciadoEnElLobby()} usa el
 * servidor por defecto y comprueba que el mapa viajado es exactamente el
 * que produce el generador con la semilla y el estilo del lobby.</p>
 */
class ServerIntegrationTest {

    private static final String CLAVE = "clave123";

    /**
     * Configuración de prueba: cuenta regresiva y héroe dormido cortos para
     * que los tests no duren más de lo que el protocolo exige.
     */
    private static ServerConfig configDePrueba(int maxTotal, int maxPorIp,
            int dormantTicks, long countdownMillis) {
        // maxRooms = 1: estos tests fijan el comportamiento de sala única de
        // F2 (auto-join tras el Hello, re-apertura con el mismo código).
        return new ServerConfig(0, CLAVE, maxTotal, maxPorIp, 60,
                5_000, 10_000, 10_000, 64, dormantTicks, countdownMillis,
                1, 5_000, 600_000, false);
    }

    private static GameServer servidor(ServerConfig config) throws IOException {
        GameServer server = new GameServer(config, new SystemClock());
        server.start();
        return server;
    }

    /** Servidor con el mapa de respaldo (vault01) y semillas de un Random con semilla. */
    private static GameServer servidorConMapaFijo(ServerConfig config) throws IOException {
        GameServer server = new GameServer(config, new SystemClock(),
                new FixedMapGenerator(), new Random(2026L));
        server.start();
        return server;
    }

    /** @return el {@link ErrorCode} del próximo {@code ErrorMsg} del cliente. */
    private static ErrorCode errorDe(FakeClient c) throws IOException {
        return ((ErrorMsg) c.readUntil(MessageType.ERROR_MSG)).code();
    }

    /** @return el jugador de id en el {@code update} (siempre existe en los tests). */
    private static RoomUpdate.RoomPlayer jugadorDe(RoomUpdate update, int id) {
        return update.players().stream().filter(p -> p.id() == id).findFirst()
                .orElseThrow(() -> new AssertionError("el jugador " + id + " no está en " + update));
    }

    private static Optional<Snapshot.SnapshotHero> heroEn(Snapshot snap, int id) {
        return snap.heroes().stream().filter(h -> h.id() == id).findFirst();
    }

    /**
     * Ponto (b): tres clientes reales juegan una partida de principio a
     * fin: Hello → RoomJoined → clase → listos → COUNTDOWN → MatchStart
     * con la cuadrícula completa de vault01 → MoveIntent → Snapshot →
     * daño de un disparo, verificado en el estado que el servidor
     * broadcastea.
     */
    @Test
    void tresClientesJueganUnaPartidaCompleta() throws Exception {
        GameServer server = servidorConMapaFijo(configDePrueba(16, 16, 60, 300));
        try {
            FakeClient ana = FakeClient.connect(server.port());
            FakeClient bob = FakeClient.connect(server.port());
            FakeClient cal = FakeClient.connect(server.port());
            int idAna = ana.join(Protocol.VERSION, "Ana", CLAVE);
            int idBob = bob.join(Protocol.VERSION, "Bob", CLAVE);
            int idCal = cal.join(Protocol.VERSION, "Cal", CLAVE);
            assertEquals(1, idAna, "el id se asigna por orden de llegada");
            assertEquals(2, idBob);
            assertEquals(3, idCal);

            // RoomJoined: código, anfitrión (el primero en llegar) y slot.
            assertRoomJoined((RoomJoined) ana.readUntil(MessageType.ROOM_JOINED),
                    server.roomCode(), 1, 0);
            assertRoomJoined((RoomJoined) bob.readUntil(MessageType.ROOM_JOINED),
                    server.roomCode(), 1, 1);
            assertRoomJoined((RoomJoined) cal.readUntil(MessageType.ROOM_JOINED),
                    server.roomCode(), 1, 2);

            // Elige clase Cal; el broadcast lo muestra en el lobby.
            cal.send(new ChooseClass(HeroClass.TANK));
            RoomUpdate update;
            do {
                update = (RoomUpdate) cal.readUntil(MessageType.ROOM_UPDATE);
            } while (jugadorDe(update, idCal).heroClass() != HeroClass.TANK);
            assertEquals(HeroClass.TANK, jugadorDe(update, idCal).heroClass());
            long semillaDelLobby = update.seed();
            assertEquals(server.manager().currentRoom().nextMatchSeed(), semillaDelLobby,
                    "el RoomUpdate anuncia la semilla del próximo mapa");

            // Los tres listos: COUNTDOWN (300 ms) y MatchStart.
            ana.send(new ReadyToggle(true));
            bob.send(new ReadyToggle(true));
            cal.send(new ReadyToggle(true));

            MatchStart start = (MatchStart) ana.readUntil(MessageType.MATCH_START);
            assertEquals(semillaDelLobby, start.seed(),
                    "el MatchStart lleva la semilla que anunció el lobby");
            assertEquals(1, start.hostId());
            WorldMap mapa = TestMaps.vault01();
            assertEquals(mapa.width(), start.cols());
            assertEquals(mapa.height(), start.rows());
            byte[] esperado = cuadraticaDelMapa(mapa);
            assertArrayEquals(esperado, start.grid(), "la cuadrícula viaja completa y exacta");
            assertEquals(15, start.core().col(), "el Núcleo está en (15,9) en vault01");
            assertEquals(9, start.core().row());
            assertEquals(15, start.spawns().get(0).col(), "spawn de Ana: (15,1)");
            assertEquals(3, start.spawns().get(1).col(), "spawn de Bob: (3,9)");
            assertEquals(27, start.spawns().get(2).col(), "spawn de Cal: (27,9)");
            assertEquals(3, start.zonas().size(), "una zona de escape por jugador");
            // Los otros dos clientes también reciben el inicio.
            assertNotNull(bob.readUntil(MessageType.MATCH_START));
            assertNotNull(cal.readUntil(MessageType.MATCH_START));

            // Ana se mueve al oeste (fila 1, pasillo abierto); Bob dispara
            // al ESTE: la bala recorre la fila 9 y llega a Cal (~1.2 s).
            ana.send(new MoveIntent(MoveIntent.WEST_BIT, 1));
            bob.send(new ShootIntent(Direction.EAST));

            boolean eventoDeDañoVisto = false;
            Snapshot conDaño = null;
            boolean anaSeMovi = false;
            long limite = System.currentTimeMillis() + 8_000;
            while (conDaño == null && System.currentTimeMillis() < limite) {
                for (Message m : ana.skipped()) {
                    if (m instanceof GameEventMsg e && e.kind() == EventKind.HERO_DAMAGED
                            && e.heroId() == idCal && e.damage() == 10) {
                        eventoDeDañoVisto = true;
                    }
                }
                ana.skipped().clear();
                Snapshot snap = (Snapshot) ana.readUntil(MessageType.SNAPSHOT);
                for (Snapshot.SnapshotHero h : snap.heroes()) {
                    if (h.id() == idCal && h.state() == HeroState.ACTIVE
                            && h.hp() == GameConfig.TANK_MAX_HP - GameConfig.SHOOTER_PRIMARY_DAMAGE) {
                        conDaño = snap; // 130 de 140: un disparo de Tirador exacto
                    }
                }
                Optional<Snapshot.SnapshotHero> anaEnSnap = heroEn(snap, idAna);
                if (anaEnSnap.isPresent() && anaEnSnap.get().xTenths() < 155) {
                    anaSeMovi = true; // partió de x=15.5 (155 en décimas)
                }
            }
            // El evento de daño puede haber llegado en la misma tanda que el
            // snapshot con 130 HP (y entonces quedó en `skipped()` al salir
            // del bucle): lo reviso una vez más.
            for (Message m : ana.skipped()) {
                if (m instanceof GameEventMsg e && e.kind() == EventKind.HERO_DAMAGED
                        && e.heroId() == idCal && e.damage() == 10) {
                    eventoDeDañoVisto = true;
                }
            }
            assertNotNull(conDaño, "el disparo de Bob debe dejar a Cal con 130 de 140");
            assertEquals(3, conDaño.heroes().size(), "los tres héroes siguen en la partida");
            assertTrue(eventoDeDañoVisto, "debe llegar el evento HERO_DAMAGED(3, 10)");
            assertTrue(anaSeMovi, "el MoveIntent de Ana debe desplazarla en el snapshot");
        } finally {
            server.stop();
        }
    }

    /**
     * Fase 4 de {@code docs/PROMPT-F2.md}: con el servidor por defecto el
     * mapa lo genera {@code RuleBasedMapGenerator}. El lobby anuncia la
     * semilla (en {@code RoomUpdate} y en {@code nextMatchSeed()}), el
     * anfitrión elige el estilo, y el {@code MatchStart} trae exactamente
     * la cuadrícula que produce el generador con esa semilla y ese estilo
     * (y no es vault01).
     */
    @Test
    void elServidorGeneraElMapaProceduralAnunciadoEnElLobby() throws Exception {
        GameServer server = servidor(configDePrueba(16, 16, 60, 300));
        try {
            FakeClient ana = FakeClient.connect(server.port());
            FakeClient bob = FakeClient.connect(server.port());
            FakeClient cal = FakeClient.connect(server.port());
            ana.join(Protocol.VERSION, "Ana", CLAVE);
            bob.join(Protocol.VERSION, "Bob", CLAVE);
            cal.join(Protocol.VERSION, "Cal", CLAVE);
            ana.readUntil(MessageType.ROOM_JOINED);
            bob.readUntil(MessageType.ROOM_JOINED);
            cal.readUntil(MessageType.ROOM_JOINED);

            // La anfitriona elige ABIERTO y el lobby anuncia la semilla.
            ana.send(new ConfigureMatch(MapStyle.ABIERTO, GameMode.EXTRACCION));
            RoomUpdate update;
            do {
                update = (RoomUpdate) ana.readUntil(MessageType.ROOM_UPDATE);
            } while (update.mapStyle() != MapStyle.ABIERTO);
            long seed = update.seed();
            assertEquals(server.manager().currentRoom().nextMatchSeed(), seed,
                    "el lobby y la sala comparten la semilla del próximo mapa");

            ana.send(new ReadyToggle(true));
            bob.send(new ReadyToggle(true));
            cal.send(new ReadyToggle(true));
            MatchStart start = (MatchStart) ana.readUntil(MessageType.MATCH_START);
            assertEquals(seed, start.seed(), "el MatchStart lleva la semilla del lobby");
            assertEquals(MapStyle.ABIERTO, start.mapStyle(),
                    "el MatchStart lleva el estilo elegido en el lobby");
            // F4 fase 5 (V6, doc 16 §2): el MatchStart lleva las opciones con
            // las que se juega — aquí los defaults de la sala (interruptores
            // DEFAULT y mutador NONE), pues nadie envió SetMatchOptions.
            assertEquals(Features.DEFAULT, start.features(),
                    "el MatchStart lleva los interruptores de la sala");
            assertEquals(Mutator.NONE, start.mutator(),
                    "sin mutador elegido, la partida se juega con NONE");

            GeneratedMap expected = RuleBasedMapGenerator.standard()
                    .generate(seed, ve.ucab.crystalheist.map.MapStyle.ABIERTO);
            assertTrue(!expected.fallback(), "el mapa de la partida no es el de respaldo");
            // F4 M6 (doc 16 §M6): la sala se juega con los interruptores
            // DEFAULT (barriles apagados), así que el World convierte los
            // barriles del generador en bloques comunes (stripBarrels) y el
            // MatchStart —construido de esa retícula— tampoco los muestra:
            // con el flag apagado el juego es el exacto del PDF.
            byte[] esperado = cuadraticaDelMapa(expected.map());
            byte barril = new ExplosiveBarrel(GameConfig.BARREL_HP).code();
            byte bloque = new DestructibleBlock(GameConfig.CRATE_HP).code();
            for (int i = 0; i < esperado.length; i++) {
                if (esperado[i] == barril) {
                    esperado[i] = bloque;
                }
            }
            assertArrayEquals(esperado, start.grid(),
                    "la cuadrícula viajada es la del generador para esa semilla y estilo");
            assertTrue(!java.util.Arrays.equals(cuadraticaDelMapa(TestMaps.vault01()), start.grid()),
                    "el mapa generado no es vault01");
            assertEquals(Math.round(expected.map().core().x()), start.core().col());
            assertEquals(Math.round(expected.map().core().y()), start.core().row());
            assertEquals(3, start.zonas().size(), "tres zonas de escape");
            assertNotNull(bob.readUntil(MessageType.MATCH_START));
            assertNotNull(cal.readUntil(MessageType.MATCH_START));
        } finally {
            server.stop();
        }
    }

    /**
     * Punto (c): si un cliente se desconecta a mitad de partida, los otros
     * siguen jugando; el héroe del caído queda {@code DORMANT} y se retira
     * del mundo al cumplir el plazo configurado.
     */
    @Test
    void unClienteQueSeVaDejaSuHeroeDormidoYLoRetiraAlCumplirElPlazo() throws Exception {
        GameServer server = servidor(configDePrueba(16, 16, 60, 300));
        try {
            FakeClient ana = FakeClient.connect(server.port());
            FakeClient bob = FakeClient.connect(server.port());
            FakeClient cal = FakeClient.connect(server.port());
            int idAna = ana.join(Protocol.VERSION, "Ana", CLAVE);
            int idBob = bob.join(Protocol.VERSION, "Bob", CLAVE);
            int idCal = cal.join(Protocol.VERSION, "Cal", CLAVE);
            ana.readUntil(MessageType.ROOM_JOINED);
            bob.readUntil(MessageType.ROOM_JOINED);
            cal.readUntil(MessageType.ROOM_JOINED);
            ana.send(new ReadyToggle(true));
            bob.send(new ReadyToggle(true));
            cal.send(new ReadyToggle(true));
            ana.readUntil(MessageType.MATCH_START);
            bob.readUntil(MessageType.MATCH_START);
            cal.readUntil(MessageType.MATCH_START);

            // Bob se va: los otros dos siguen recibiendo snapshots.
            bob.close();

            Snapshot conDormido = null;
            Snapshot sinBob = null;
            long limite = System.currentTimeMillis() + 8_000;
            while ((conDormido == null || sinBob == null)
                    && System.currentTimeMillis() < limite) {
                Snapshot snap = (Snapshot) cal.readUntil(MessageType.SNAPSHOT);
                for (Snapshot.SnapshotHero h : snap.heroes()) {
                    if (h.id() == idBob && h.state() == HeroState.DORMANT) {
                        conDormido = snap;
                    }
                }
                if (snap.heroes().size() == 2) {
                    sinBob = snap;
                }
            }
            assertNotNull(conDormido, "el héroe de Bob debe quedar DORMANT, no borrarse al instante");
            assertNotNull(sinBob, "al cumplir el plazo (60 ticks) el héroe de Bob se retira");
            assertTrue(sinBob.tick() > 0, "la partida sigue avanzando sin Bob");
            assertTrue(heroEn(sinBob, idAna).orElseThrow().state() == HeroState.ACTIVE,
                    "Ana sigue activa");
            assertTrue(heroEn(sinBob, idCal).orElseThrow().state() == HeroState.ACTIVE,
                    "Cal sigue activo");
        } finally {
            server.stop();
        }
    }

    /**
     * F3 fase 5 (RF-21): la partida solo termina cuando se retiran todos los
     * héroes (o hay victoria). Si los dos rivales se van y sus héroes
     * cumplen el plazo de dormido, el que queda sigue jugando solo: el
     * snapshot baja a un héroe y la partida continúa. (El {@code MatchEnd}
     * con stats se verifica en {@link MatchSessionTest}: por socket solo
     * llegaría a un cliente conectado en el instante del cierre, y ese
     * instante —victoria con 10 cristales— lo cubre el runbook en vivo.)
     */
    @Test
    void siSeVanLosDosRivalesElQueQuedaSigueJugandoSolo() throws Exception {
        GameServer server = servidor(configDePrueba(16, 16, 60, 300));
        try {
            FakeClient ana = FakeClient.connect(server.port());
            FakeClient bob = FakeClient.connect(server.port());
            FakeClient cal = FakeClient.connect(server.port());
            int idAna = ana.join(Protocol.VERSION, "Ana", CLAVE);
            bob.join(Protocol.VERSION, "Bob", CLAVE);
            cal.join(Protocol.VERSION, "Cal", CLAVE);
            ana.readUntil(MessageType.ROOM_JOINED);
            bob.readUntil(MessageType.ROOM_JOINED);
            cal.readUntil(MessageType.ROOM_JOINED);
            ana.send(new ReadyToggle(true));
            bob.send(new ReadyToggle(true));
            cal.send(new ReadyToggle(true));
            ana.readUntil(MessageType.MATCH_START);
            bob.readUntil(MessageType.MATCH_START);
            cal.readUntil(MessageType.MATCH_START);

            // Bob y Cal se van: sus héroes quedan dormidos y se retiran a los
            // 60 ticks (2 s). Ana no debe quedar bloqueada: sigue jugando sola.
            bob.close();
            cal.close();

            Snapshot solo = null;
            long limite = System.currentTimeMillis() + 8_000;
            while (solo == null && System.currentTimeMillis() < limite) {
                Snapshot snap = (Snapshot) ana.readUntil(MessageType.SNAPSHOT);
                if (snap.heroes().size() == 1) {
                    solo = snap;
                }
            }
            assertNotNull(solo,
                    "al retirarse los dos rivales el snapshot debe quedar con un héroe");
            assertTrue(solo.tick() > 0, "la partida sigue avanzando: no terminó");
            assertEquals(HeroState.ACTIVE, heroEn(solo, idAna).orElseThrow().state(),
                    "Ana sigue activa jugando sola");
        } finally {
            server.stop();
        }
    }

    /**
     * Punto (d): un {@code Hello} con versión, clave o nombre inválidos
     * recibe su {@code ErrorMsg} y el servidor cierra la conexión
     * (decisión 8: el error mata solo esa conexión).
     */
    @Test
    void unHelloInvalidoRecibeElErrorCorrespondienteYElServidorCierra() throws Exception {
        GameServer server = servidor(configDePrueba(16, 16, 60, 3_000));
        try {
            // Versión incompatible.
            FakeClient c = FakeClient.connect(server.port());
            c.send(new Hello(Protocol.VERSION + 1, "Ana", CLAVE));
            assertEquals(ErrorCode.VERSION_INCOMPATIBLE, errorDe(c));
            assertNull(c.read(), "el servidor debe cerrar la conexión tras el error");
            c.close();

            // Clave incorrecta.
            c = FakeClient.connect(server.port());
            c.send(new Hello(Protocol.VERSION, "Ana", "otra-clave"));
            assertEquals(ErrorCode.CLAVE_INCORRECTA, errorDe(c));
            assertNull(c.read());
            c.close();

            // Nombre vacío (los espacios se recortan antes de validar).
            c = FakeClient.connect(server.port());
            c.send(new Hello(Protocol.VERSION, "   ", CLAVE));
            assertEquals(ErrorCode.NOMBRE_INVALIDO, errorDe(c));
            assertNull(c.read());
            c.close();

            // El servidor sigue aceptando clientes válidos. (Los ids se
            // asignan por orden de llegada: los tres saludos inválidos
            // anteriores ya consumieron el 1, 2 y el 3.)
            c = FakeClient.connect(server.port());
            int idValido = c.join(Protocol.VERSION, "Ana", CLAVE);
            assertTrue(idValido > 0, "el servidor sigue asignando ids a clientes válidos");
            c.readUntil(MessageType.ROOM_JOINED);
            c.close();
        } finally {
            server.stop();
        }
    }

    /**
     * Punto (e): al llegar el tope de conexiones totales, la que no cupo
     * recibe {@code SERVIDOR_LLENO} y se cierra (decisión 10).
     */
    @Test
    void laConexionQueNoCupoEnElTopeTotalRecibeServidorLleno() throws Exception {
        GameServer server = servidor(configDePrueba(4, 16, 60, 3_000));
        try {
            List<FakeClient> vivos = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                FakeClient c = FakeClient.connect(server.port());
                c.join(Protocol.VERSION, "j" + i, CLAVE);
                vivos.add(c);
            }
            FakeClient extra = FakeClient.connect(server.port());
            extra.send(new Hello(Protocol.VERSION, "extra", CLAVE));
            assertEquals(ErrorCode.SERVIDOR_LLENO, errorDe(extra));
            assertNull(extra.read(), "la conexión que no cupo se cierra");
            extra.close();
            vivos.forEach(FakeClient::close);
        } finally {
            server.stop();
        }
    }

    /** Punto (e, caso por IP): el tope por dirección también cierra con el mismo error. */
    @Test
    void laConexionQueNoCupoEnElTopePorIPLlenaRecibeServidorLleno() throws Exception {
        GameServer server = servidor(configDePrueba(16, 3, 60, 3_000));
        try {
            List<FakeClient> vivos = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                FakeClient c = FakeClient.connect(server.port());
                c.join(Protocol.VERSION, "j" + i, CLAVE);
                vivos.add(c);
            }
            FakeClient extra = FakeClient.connect(server.port());
            extra.send(new Hello(Protocol.VERSION, "extra", CLAVE));
            assertEquals(ErrorCode.SERVIDOR_LLENO, errorDe(extra));
            assertNull(extra.read());
            extra.close();
            vivos.forEach(FakeClient::close);
        } finally {
            server.stop();
        }
    }

    /**
     * Punto (f): una sala vacía se cierra al cumplir 10 s (decisión 9), con
     * el reloj inyectado y la máquina de estados sin hilo (runOnce). Caso
     * que viola el plazo (9 999 ms) y caso que lo cumple (10 000 ms).
     */
    @Test
    void laSalaVaciaSeCierraAPasadosDiezSegundos() {
        ServerConfig cfg = configDePrueba(16, 16, 60, 3_000);
        FakeClock relojGestor = new FakeClock(); // la sala inicial del gestor queda congelada
        FakeClock relojSala = new FakeClock();
        RoomManager gestor = new RoomManager(cfg, relojGestor, "AAAA");
        Room sala = new Room("BBBB", cfg, relojSala, gestor);

        sala.submit(new RoomCommand.Join(1, "Ana"));
        sala.runOnce();
        sala.submit(new RoomCommand.Disconnect(1));
        sala.runOnce(); // vacía: empieza a correr el plazo

        // Caso que viola: 9 999 ms no bastan.
        relojSala.advance(9_999);
        sala.runOnce();
        assertEquals(RoomState.OPEN, sala.state(), "a 9 999 ms la sala sigue abierta");

        // Caso que cumple: cruzar los 10 s la cierra.
        relojSala.advance(1);
        sala.runOnce();
        assertEquals(RoomState.CLOSED, sala.state());

        // El gestor re-abre la sala CONSERVANDO el código (decisión 9).
        Room reabierta = gestor.currentRoom();
        assertEquals("BBBB", reabierta.code());
        assertEquals(RoomState.OPEN, reabierta.state());
    }

    /** Punto (f, complemento): un jugador nuevo que llega reinicia el plazo de cierre. */
    @Test
    void laLlegadaDeUnJugadorNuevoReiniciaElPlazoDeCierre() {
        ServerConfig cfg = configDePrueba(16, 16, 60, 3_000);
        FakeClock relojGestor = new FakeClock();
        FakeClock relojSala = new FakeClock();
        RoomManager gestor = new RoomManager(cfg, relojGestor, "AAAA");
        Room sala = new Room("BBBB", cfg, relojSala, gestor);

        sala.submit(new RoomCommand.Join(1, "Ana"));
        sala.runOnce();
        sala.submit(new RoomCommand.Disconnect(1));
        sala.runOnce(); // vacía desde t=0

        // A los 5 s llega Bob: si el plazo no se reinicia, la sala se cerraría a t=10 s.
        relojSala.advance(5_000);
        sala.submit(new RoomCommand.Join(2, "Bob"));
        sala.runOnce();
        assertEquals(RoomState.OPEN, sala.state());

        // Bob se va a t=15 s: el plazo corre desde entonces, no desde t=0.
        relojSala.advance(10_000);
        sala.submit(new RoomCommand.Disconnect(2));
        sala.runOnce();
        relojSala.advance(9_999);
        sala.runOnce();
        assertEquals(RoomState.OPEN, sala.state(),
                "a t=24 999 ms solo pasaron 9 999 ms desde la última salida");
        relojSala.advance(1);
        sala.runOnce();
        assertEquals(RoomState.CLOSED, sala.state());
    }

    /**
     * F4 fase 4 (doc 15 §3): una sala {@code OPEN} con jugadores pero
     * <b>sin actividad</b> (nadie listo ni actuando) se cierra a los 10 min.
     * Caso que viola el plazo (9 min 59 s) y caso que lo cumple (10 min), con
     * el reloj inyectado y la máquina de estados sin hilo (runOnce).
     */
    @Test
    void laSalaConJugadoresInactivaSeCierraADiezMinutos() {
        ServerConfig cfg = configDePrueba(16, 16, 60, 3_000);
        FakeClock relojGestor = new FakeClock();
        FakeClock relojSala = new FakeClock();
        RoomManager gestor = new RoomManager(cfg, relojGestor, "AAAA");
        Room sala = new Room("BBBB", cfg, relojSala, gestor);

        sala.submit(new RoomCommand.Join(1, "Ana"));
        sala.runOnce();
        assertEquals(RoomState.OPEN, sala.state());

        // Caso que viola: 9 min 59 s no bastan.
        relojSala.advance(599_999);
        sala.runOnce();
        assertEquals(RoomState.OPEN, sala.state(), "a 9 min 59 s la sala sigue abierta");

        // Caso que cumple: cruzar los 10 min la cierra.
        relojSala.advance(1);
        sala.runOnce();
        assertEquals(RoomState.CLOSED, sala.state());
    }

    /**
     * F4 fase 4: la actividad reinicia el plazo de inactividad. Ana se lista
     * a los 9 min de llegar: el plazo corre desde <em>ese</em> gesto, no desde
     * la llegada (con un puesto listo no arranca la cuenta: {@code allReady}
     * exige los 3).
     */
    @Test
    void laActividadReiniciaElPlazoDeCierreInactivo() {
        ServerConfig cfg = configDePrueba(16, 16, 60, 3_000);
        FakeClock relojGestor = new FakeClock();
        FakeClock relojSala = new FakeClock();
        RoomManager gestor = new RoomManager(cfg, relojGestor, "AAAA");
        Room sala = new Room("BBBB", cfg, relojSala, gestor);

        sala.submit(new RoomCommand.Join(1, "Ana"));
        sala.runOnce();

        // A los 9 min Ana se lista: la actividad reinicia el plazo.
        relojSala.advance(540_000);
        sala.submit(new RoomCommand.ReadyToggleMsg(1, true));
        sala.runOnce();
        assertEquals(RoomState.OPEN, sala.state(),
                "listarse solo (1 de 3) no arranca la cuenta");

        // t = 18 min 59 s (9 min 59 s desde el listarse): sigue abierta.
        relojSala.advance(599_999);
        sala.runOnce();
        assertEquals(RoomState.OPEN, sala.state(),
                "a t = 18 min 59 s solo pasaron 9 min 59 s desde la última acción");

        // t = 19 min (10 min desde el listarse): cerrada.
        relojSala.advance(1);
        sala.runOnce();
        assertEquals(RoomState.CLOSED, sala.state());
    }

    /**
     * F4 fase 4: una sala con <b>partida en curso</b> nunca se cierra por
     * inactividad — el plazo solo aplica a salas {@code OPEN} (doc 15 §3). La
     * cuenta regresiva ya pasó a {@code IN_MATCH}; 10 min de reloj sin
     * comandos no la cierran.
     */
    @Test
    void unaSalaConPartidaEnCursoNoSeCierraPorInactividad() {
        ServerConfig cfg = configDePrueba(16, 16, 60, 3_000);
        FakeClock relojGestor = new FakeClock();
        FakeClock relojSala = new FakeClock();
        RoomManager gestor = new RoomManager(cfg, relojGestor, "AAAA");
        Room sala = new Room("BBBB", cfg, relojSala, gestor);

        // Tres sentados y listos → COUNTDOWN → (a los 3 s) IN_MATCH.
        sala.submit(new RoomCommand.Join(1, "Ana"));
        sala.submit(new RoomCommand.Join(2, "Bob"));
        sala.submit(new RoomCommand.Join(3, "Cal"));
        sala.runOnce();
        sala.submit(new RoomCommand.ReadyToggleMsg(1, true));
        sala.submit(new RoomCommand.ReadyToggleMsg(2, true));
        sala.submit(new RoomCommand.ReadyToggleMsg(3, true));
        sala.runOnce();
        assertEquals(RoomState.COUNTDOWN, sala.state());
        relojSala.advance(3_000);
        sala.runOnce();
        assertEquals(RoomState.IN_MATCH, sala.state(), "la partida arranca tras la cuenta");

        // 10 min de inactividad en plena partida: la sala no se cierra.
        relojSala.advance(600_000);
        sala.runOnce();
        assertEquals(RoomState.IN_MATCH, sala.state(),
                "una partida en curso no se cierra por inactividad");
    }

    /**
     * Punto (g): {@code ConfigureMatch} lo envía solo el anfitrión; quien
     * no lo es recibe {@code NO_ERES_ANFITRION} (decisión 8), y el
     * anfitrión sí puede cambiar las opciones.
     */
    @Test
    void configurarLaPartidaSinSerAnfitrionRecibeError() throws Exception {
        GameServer server = servidor(configDePrueba(16, 16, 60, 3_000));
        try {
            FakeClient ana = FakeClient.connect(server.port());
            int idAna = ana.join(Protocol.VERSION, "Ana", CLAVE);
            ana.readUntil(MessageType.ROOM_JOINED);
            FakeClient bob = FakeClient.connect(server.port());
            int idBob = bob.join(Protocol.VERSION, "Bob", CLAVE);
            bob.readUntil(MessageType.ROOM_JOINED);

            // Bob no es anfitrión: error.
            bob.send(new ConfigureMatch(MapStyle.ABIERTO, GameMode.EXTRACCION));
            assertEquals(ErrorCode.NO_ERES_ANFITRION, errorDe(bob));

            // Ana sí es anfitrión: el cambio viaja en el broadcast.
            ana.send(new ConfigureMatch(MapStyle.ABIERTO, GameMode.EXTRACCION));
            RoomUpdate update;
            do {
                update = (RoomUpdate) ana.readUntil(MessageType.ROOM_UPDATE);
            } while (update.mapStyle() != MapStyle.ABIERTO);
            assertEquals(MapStyle.ABIERTO, update.mapStyle());
            assertEquals(GameMode.EXTRACCION, update.mode());
            assertNull(jugadorDe(update, idBob).heroClass(),
                    "quien no eligió clase se muestra sin clase en el lobby");
        } finally {
            server.stop();
        }
    }

    /**
     * Punto (h): si el anfitrión se va, el rol pasa al siguiente por orden
     * de llegada (decisión 8) sin que los demás pierdan la sala.
     */
    @Test
    void cuandoElAnfitrionSeVaElRolPasaAlSiguientePorOrdenDeLlegada() throws Exception {
        GameServer server = servidor(configDePrueba(16, 16, 60, 3_000));
        try {
            FakeClient ana = FakeClient.connect(server.port());
            int idAna = ana.join(Protocol.VERSION, "Ana", CLAVE);
            ana.readUntil(MessageType.ROOM_JOINED);
            FakeClient bob = FakeClient.connect(server.port());
            int idBob = bob.join(Protocol.VERSION, "Bob", CLAVE);
            RoomJoined joined = (RoomJoined) bob.readUntil(MessageType.ROOM_JOINED);
            assertEquals(idAna, joined.hostId(), "al entrar Bob, la sala tiene anfitrión");

            // Ana (anfitriona) se va.
            ana.close();

            RoomUpdate update;
            do {
                update = (RoomUpdate) bob.readUntil(MessageType.ROOM_UPDATE);
            } while (update.players().size() != 1);
            assertEquals(1, update.players().size(), "solo queda Bob en la sala");
            RoomUpdate.RoomPlayer bobSole = update.players().get(0);
            assertEquals(idBob, bobSole.id());
            assertTrue(bobSole.isHost(), "el rol de anfitrión pasa al siguiente por orden de llegada");
        } finally {
            server.stop();
        }
    }

    /** El {@code Ping} de keepalive recibe su {@code Pong} con el mismo timestamp (doc 15 §7). */
    @Test
    void unPingRecibeUnPongConElMismoTimestamp() throws Exception {
        GameServer server = servidor(configDePrueba(16, 16, 60, 3_000));
        try {
            FakeClient c = FakeClient.connect(server.port());
            c.join(Protocol.VERSION, "Ana", CLAVE);
            c.send(new Ping(1234L));
            Pong pong = (Pong) c.readUntil(MessageType.PONG);
            assertEquals(1234L, pong.timestamp());
        } finally {
            server.stop();
        }
    }

    /**
     * Endurecimiento (fase 5): si el primer mensaje ({@code Hello}) no
     * llega dentro del plazo configurado, el servidor cierra la conexión.
     */
    @Test
    void elHelloQueNoLlegaEnElPlazoCierraLaConexion() throws Exception {
        ServerConfig cfg = new ServerConfig(0, CLAVE, 16, 16, 60,
                250, 10_000, 10_000, 64, 60, 3_000, 1, 5_000, 600_000, false);
        GameServer server = servidor(cfg);
        try {
            FakeClient mudo = FakeClient.connect(server.port());
            assertNull(mudo.readWithin(2500),
                    "sin Hello en el plazo, el servidor cierra la conexión");
            mudo.close();
        } finally {
            server.stop();
        }
    }

    /**
     * Endurecimiento (fase 5): por encima de {@code maxMessagesPerSecond} el
     * exceso se ignora (no se aplica) y la conexión sigue viva (doc 10,
     * decisión 10).
     */
    @Test
    void elExcesoDeMensajesPorSegundoSeIgnoraYLaConexionSigueViva() throws Exception {
        ServerConfig cfg = new ServerConfig(0, CLAVE, 16, 16, 2,
                5_000, 10_000, 10_000, 64, 60, 3_000, 1, 5_000, 600_000, false);
        GameServer server = servidor(cfg);
        try {
            FakeClient ana = FakeClient.connect(server.port());
            ana.join(Protocol.VERSION, "Ana", CLAVE);
            ana.readUntil(MessageType.ROOM_JOINED);
            // Tres ConfigureMatch en la misma ventana con límite 2: el
            // tercero se ignora, los dos primeros se aplican en orden.
            ana.send(new ConfigureMatch(MapStyle.ABIERTO, GameMode.EXTRACCION));
            ana.send(new ConfigureMatch(MapStyle.CRUCES, GameMode.EXTRACCION));
            ana.send(new ConfigureMatch(MapStyle.LABERINTO, GameMode.EXTRACCION));
            RoomUpdate update;
            do {
                update = (RoomUpdate) ana.readUntil(MessageType.ROOM_UPDATE);
            } while (update.mapStyle() != MapStyle.ABIERTO);
            do {
                update = (RoomUpdate) ana.readUntil(MessageType.ROOM_UPDATE);
            } while (update.mapStyle() != MapStyle.CRUCES);
            assertNull(ana.readWithin(400),
                    "el tercer ConfigureMatch (sobre el límite) no debe generar otro update");
            ana.send(new Ping(77L));
            Pong pong = (Pong) ana.readUntil(MessageType.PONG);
            assertEquals(77L, pong.timestamp(),
                    "la conexión sigue viva tras ignorar el exceso");
        } finally {
            server.stop();
        }
    }

    /**
     * Cierre limpio (fase 5, doc 13 §4.2 regla 5): al apagar el servidor
     * (p. ej. el anfitrión LAN cierra la ventana), cada cliente recibe
     * {@code ErrorMsg(SERVIDOR_CERRADO)} y la conexión se cierra.
     */
    @Test
    void alCerrarElServidorLosClientesRecibenServidorCerrado() throws Exception {
        GameServer server = servidor(configDePrueba(16, 16, 60, 3_000));
        FakeClient ana = FakeClient.connect(server.port());
        try {
            ana.join(Protocol.VERSION, "Ana", CLAVE);
            ana.readUntil(MessageType.ROOM_JOINED);
            server.stop();
            ErrorMsg error = (ErrorMsg) ana.readUntil(MessageType.ERROR_MSG);
            assertEquals(ErrorCode.SERVIDOR_CERRADO, error.code());
            assertNull(ana.read(), "el servidor cierra la conexión tras avisar");
        } finally {
            ana.close();
            server.stop();
        }
    }

    /** {@link GameServer#playersConnected()} refleja las conexiones vivas (menú LAN, doc 13 §4.2). */
    @Test
    void playersConnectedCuentaLasConexionesVivas() throws Exception {
        GameServer server = servidor(configDePrueba(16, 16, 60, 3_000));
        try {
            assertEquals(0, server.playersConnected());
            FakeClient ana = FakeClient.connect(server.port());
            ana.join(Protocol.VERSION, "Ana", CLAVE);
            FakeClient bob = FakeClient.connect(server.port());
            bob.join(Protocol.VERSION, "Bob", CLAVE);
            esperarHasta(() -> server.playersConnected() == 2, 2000);
            assertEquals(2, server.playersConnected());
            ana.close();
            esperarHasta(() -> server.playersConnected() == 1, 2000);
            assertEquals(1, server.playersConnected(),
                    "al irse Ana solo queda la conexión de Bob");
            bob.close();
        } finally {
            server.stop();
        }
    }

    /**
     * Si el puerto está ocupado, {@link GameServer#start()} falla con una
     * {@code IOException} (el menú muestra "Puerto en uso") y deja el
     * servidor en estado reutilizable para reintentar.
     */
    @Test
    void unPuertoOcupadoFallaYSePuedeReintentar() throws Exception {
        java.net.ServerSocket ocupado = new java.net.ServerSocket(0);
        int puerto = ocupado.getLocalPort();
        ServerConfig cfg = new ServerConfig(puerto, CLAVE, 16, 16, 60,
                5_000, 10_000, 10_000, 64, 60, 3_000, 1, 5_000, 600_000, false);
        GameServer server = new GameServer(cfg, new SystemClock(),
                new FixedMapGenerator(), new Random(1L));
        try {
            assertThrows(IOException.class, server::start,
                    "el puerto ocupado debe fallar con IOException");
            ocupado.close();
            server.start();
            assertEquals(puerto, server.port());
        } finally {
            try {
                ocupado.close();
            } catch (IOException ignored) {
                // ya estaba cerrado
            }
            server.stop();
        }
    }

    private static void esperarHasta(java.util.function.BooleanSupplier condition, long timeoutMillis)
            throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMillis;
        while (!condition.getAsBoolean() && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
    }

    private static void assertRoomJoined(RoomJoined joined, String code, int hostId, int slot) {
        assertEquals(code, joined.code());
        assertEquals(hostId, joined.hostId());
        assertEquals(slot, joined.slot());
    }

    /** @return la cuadrícula esperada del mapa (byte por casilla, fila a fila). */
    private static byte[] cuadraticaDelMapa(WorldMap mapa) {
        byte[] grid = new byte[mapa.width() * mapa.height()];
        for (int row = 0; row < mapa.height(); row++) {
            for (int col = 0; col < mapa.width(); col++) {
                grid[row * mapa.width() + col] = mapa.grid()[row][col].code();
            }
        }
        return grid;
    }
}
