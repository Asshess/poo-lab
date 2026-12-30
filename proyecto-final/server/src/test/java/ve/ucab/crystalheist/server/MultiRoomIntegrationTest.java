package ve.ucab.crystalheist.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import ve.ucab.crystalheist.net.CreateRoom;
import ve.ucab.crystalheist.net.ErrorCode;
import ve.ucab.crystalheist.net.ErrorMsg;
import ve.ucab.crystalheist.net.JoinRoom;
import ve.ucab.crystalheist.net.Leave;
import ve.ucab.crystalheist.net.ListRooms;
import ve.ucab.crystalheist.net.MatchStart;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.MessageType;
import ve.ucab.crystalheist.net.MoveIntent;
import ve.ucab.crystalheist.net.Ping;
import ve.ucab.crystalheist.net.Pong;
import ve.ucab.crystalheist.net.Protocol;
import ve.ucab.crystalheist.net.QuickPlay;
import ve.ucab.crystalheist.net.ReadyToggle;
import ve.ucab.crystalheist.net.Rematch;
import ve.ucab.crystalheist.net.RoomInfo;
import ve.ucab.crystalheist.net.RoomJoined;
import ve.ucab.crystalheist.net.RoomList;
import ve.ucab.crystalheist.net.RoomState;
import ve.ucab.crystalheist.net.RoomUpdate;
import ve.ucab.crystalheist.net.RoomVisibility;
import ve.ucab.crystalheist.net.SetMatchOptions;
import ve.ucab.crystalheist.net.Snapshot;
import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.Mutator;
import ve.ucab.crystalheist.util.SystemClock;
import org.junit.jupiter.api.Test;

/**
 * Tests de integración del modo multi-sala (F3 fase 7, doc 15):
 * {@link GameServer} real con {@code maxRooms > 1} y clientes reales de
 * sockets ({@link FakeClient}). Cubren la selección de sala por red
 * (partida rápida, crear, unirse con código, lista de públicas), los
 * errores ({@code SALA_NO_EXISTE}, {@code SALA_LLENA},
 * {@code SALA_EN_PARTIDA}, {@code SERVIDOR_LLENO},
 * {@code DEMASIADAS_SOLICITUDES}), la separación de dos partidas
 * simultáneas y el retiro de la sala vacía del registro.
 *
 * <p>El comportamiento de sala única (auto-join tras el {@code Hello},
 * re-apertura con el mismo código) sigue fijado en
 * {@link ServerIntegrationTest}, que corre con {@code maxRooms = 1}.</p>
 */
class MultiRoomIntegrationTest {

    private static final String CLAVE = "clave123";

    /** Config multi-sala con plazos cortos para que los tests no duren. */
    private static ServerConfig configMulti(int maxRooms, long emptyRoomCloseMillis) {
        return new ServerConfig(0, CLAVE, 16, 16, 60,
                5_000, 10_000, emptyRoomCloseMillis, 64, 300, 300,
                maxRooms, 5_000, 600_000, false);
    }

    private static GameServer servidor(ServerConfig config) throws IOException {
        GameServer server = new GameServer(config, new SystemClock());
        server.start();
        return server;
    }

    /** Drena los mensajes pendientes de un cliente (broadcasts del lobby). */
    private static void drenar(FakeClient client) throws IOException {
        while (client.readWithin(300) != null) {
            // solo se descarta lo pendiente
        }
    }

    // ------------------------------------------------------------------
    // Partida rápida y creación (doc 15 §3 y §6)
    // ------------------------------------------------------------------

    @Test
    void rapidaYCrearRepartenLosClientesEnLasSalas() throws Exception {
        GameServer server = servidor(configMulti(4, 10_000));
        try (FakeClient ana = FakeClient.connect(server.port());
                FakeClient bob = FakeClient.connect(server.port());
                FakeClient cal = FakeClient.connect(server.port());
                FakeClient dan = FakeClient.connect(server.port())) {
            int idAna = ana.join(Protocol.VERSION, "Ana", CLAVE);
            int idBob = bob.join(Protocol.VERSION, "Bob", CLAVE);
            int idCal = cal.join(Protocol.VERSION, "Cal", CLAVE);
            int idDan = dan.join(Protocol.VERSION, "Dan", CLAVE);

            ana.send(new QuickPlay());
            RoomJoined joAna = (RoomJoined) ana.readUntil(MessageType.ROOM_JOINED);
            bob.send(new QuickPlay());
            RoomJoined joBob = (RoomJoined) bob.readUntil(MessageType.ROOM_JOINED);
            cal.send(new CreateRoom(RoomVisibility.PUBLIC));
            RoomJoined joCal = (RoomJoined) cal.readUntil(MessageType.ROOM_JOINED);
            dan.send(new QuickPlay());
            RoomJoined joDan = (RoomJoined) dan.readUntil(MessageType.ROOM_JOINED);

            assertEquals(joAna.code(), joBob.code(),
                    "los dos rápidos van a la misma sala (la más antigua con puesto)");
            assertNotEquals(joAna.code(), joCal.code(),
                    "Crear sala genera una sala nueva, distinta de la rápida");
            assertEquals(joAna.code(), joDan.code(),
                    "el tercer rápido completa la sala más antigua antes de crear otra");
            assertEquals(idAna, joAna.hostId(), "Ana es la anfitriona de la sala rápida");
            assertEquals(1, joBob.slot());
            assertEquals(2, joDan.slot(), "Dan completa la sala rápida");
            assertEquals(idCal, joCal.hostId(), "el creador es el anfitrión de su sala");
            assertEquals(0, joCal.slot());

            // La lista de públicas muestra las dos salas, orden por creación.
            dan.send(new ListRooms());
            RoomList lista = (RoomList) dan.readUntil(MessageType.ROOM_LIST);
            List<RoomInfo> publicas = lista.rooms();
            assertEquals(2, publicas.size(), "las dos salas son públicas");
            assertEquals(joAna.code(), publicas.get(0).code(), "la más antigua primero");
            assertEquals(3, publicas.get(0).players());
            assertEquals(3, publicas.get(0).maxPlayers());
            assertFalse(publicas.get(0).joinable(), "llena: no admite a nadie");
            assertEquals(joCal.code(), publicas.get(1).code());
            assertEquals(1, publicas.get(1).players());
            assertTrue(publicas.get(1).joinable());
        } finally {
            server.stop();
        }
    }

    /**
     * F4 fase 5 (V6, doc 16 §2): {@code SET_MATCH_OPTIONS} — el anfitrión
     * cambia mutador e interruptores en el lobby y el cambio llega a todos
     * por {@code RoomUpdate}. Un no anfitrión recibe {@code
     * NO_ERES_ANFITRION} y no mueve el estado; con M3 apagado la sala
     * normaliza el mutador a {@code NONE} (el lobby no miente).
     */
    @Test
    void setMatchOptionsSoloAnfitrionYPropagaPorRoomUpdate() throws Exception {
        GameServer server = servidor(configMulti(4, 10_000));
        try (FakeClient ana = FakeClient.connect(server.port());
                FakeClient bob = FakeClient.connect(server.port())) {
            ana.join(Protocol.VERSION, "Ana", CLAVE);
            bob.join(Protocol.VERSION, "Bob", CLAVE);
            ana.send(new QuickPlay());
            RoomJoined joAna = (RoomJoined) ana.readUntil(MessageType.ROOM_JOINED);
            bob.send(new JoinRoom(joAna.code()));
            bob.readUntil(MessageType.ROOM_JOINED);
            drenar(ana);
            drenar(bob);

            // El anfitrión cambia el mutador con M3 encendido (DEFAULT).
            ana.send(new SetMatchOptions(Features.DEFAULT, Mutator.TURBO));
            RoomUpdate updAna = (RoomUpdate) ana.readUntil(MessageType.ROOM_UPDATE);
            RoomUpdate updBob = (RoomUpdate) bob.readUntil(MessageType.ROOM_UPDATE);
            assertEquals(Mutator.TURBO, updAna.mutator(), "el cambio del anfitrión se difunde");
            assertEquals(Features.DEFAULT, updAna.features(), "los interruptores viajan en el update");
            assertEquals(Mutator.TURBO, updBob.mutator(), "el invitado ve el estado real");

            // Un no anfitrión intenta: recibe NO_ERES_ANFITRION y no mueve nada.
            drenar(bob);
            bob.send(new SetMatchOptions(Features.NONE, Mutator.PLOMO));
            ErrorMsg err = (ErrorMsg) bob.readUntil(MessageType.ERROR_MSG);
            assertEquals(ErrorCode.NO_ERES_ANFITRION, err.code(),
                    "el rechazo nombra que no es anfitrión");
            drenar(ana);
            assertNull(ana.readWithin(300), "el cambio rechazado no genera RoomUpdate");

            // Con M3 apagado la sala normaliza el mutador a NONE.
            ana.send(new SetMatchOptions(Features.NONE, Mutator.TURBO));
            RoomUpdate norm = (RoomUpdate) ana.readUntil(MessageType.ROOM_UPDATE);
            assertEquals(Mutator.NONE, norm.mutator(), "con M3 apagado el mutador se normaliza");
            assertEquals(Features.NONE, norm.features());
        } finally {
            server.stop();
        }
    }

    @Test
    void lasPrivadasNoSalenEnLaListaYPeroSeUnenConCodigoNormalizado() throws Exception {
        GameServer server = servidor(configMulti(4, 10_000));
        try (FakeClient ana = FakeClient.connect(server.port());
                FakeClient bob = FakeClient.connect(server.port());
                FakeClient cal = FakeClient.connect(server.port());
                FakeClient dan = FakeClient.connect(server.port())) {
            ana.join(Protocol.VERSION, "Ana", CLAVE);
            bob.join(Protocol.VERSION, "Bob", CLAVE);
            cal.join(Protocol.VERSION, "Cal", CLAVE);
            dan.join(Protocol.VERSION, "Dan", CLAVE);

            ana.send(new QuickPlay());
            String salaAna = ((RoomJoined) ana.readUntil(MessageType.ROOM_JOINED)).code();
            bob.send(new CreateRoom(RoomVisibility.PRIVATE));
            RoomJoined joBob = (RoomJoined) bob.readUntil(MessageType.ROOM_JOINED);
            String salaPrivada = joBob.code();
            assertNotEquals(salaAna, salaPrivada);

            // La lista de públicas solo trae la sala de Ana.
            cal.send(new ListRooms());
            RoomList lista = (RoomList) cal.readUntil(MessageType.ROOM_LIST);
            assertEquals(1, lista.rooms().size(), "la privada no sale en la lista");
            assertEquals(salaAna, lista.rooms().get(0).code());

            // El código de la privada se une normalizado (minúsculas y espacios).
            cal.send(new JoinRoom("  " + salaPrivada.toLowerCase() + " "));
            RoomJoined joCal = (RoomJoined) cal.readUntil(MessageType.ROOM_JOINED);
            assertEquals(salaPrivada, joCal.code(), "normalizeCode aceptó el código raro");

            // Un código imposible no existe.
            dan.send(new JoinRoom("ZZZZ"));
            ErrorMsg err = (ErrorMsg) dan.readUntil(MessageType.ERROR_MSG);
            assertEquals(ErrorCode.SALA_NO_EXISTE, err.code());
            dan.send(new JoinRoom(""));
            err = (ErrorMsg) dan.readUntil(MessageType.ERROR_MSG);
            assertEquals(ErrorCode.SALA_NO_EXISTE, err.code());
        } finally {
            server.stop();
        }
    }

    @Test
    void noSePuedeEstarEnDosSalasALaVez() throws Exception {
        GameServer server = servidor(configMulti(4, 10_000));
        try (FakeClient ana = FakeClient.connect(server.port());
                FakeClient bob = FakeClient.connect(server.port())) {
            ana.join(Protocol.VERSION, "Ana", CLAVE);
            bob.join(Protocol.VERSION, "Bob", CLAVE);

            ana.send(new QuickPlay());
            RoomJoined joAna = (RoomJoined) ana.readUntil(MessageType.ROOM_JOINED);
            drenar(ana); // se descarta el RoomUpdate del propio join

            // Ana ya está en una sala: una segunda selección se ignora
            // (no recibe un segundo RoomJoined ni error).
            ana.send(new QuickPlay());
            assertNull(ana.readWithin(600), "QuickPlay con sala asignada se ignora");
            ana.send(new JoinRoom(joAna.code()));
            assertNull(ana.readWithin(600), "JoinRoom con sala asignada se ignora");
            ana.send(new CreateRoom(RoomVisibility.PUBLIC));
            assertNull(ana.readWithin(600), "CreateRoom con sala asignada se ignora");
        } finally {
            server.stop();
        }
    }

    // ------------------------------------------------------------------
    // Espera de puesto y promoción (F2 intacto en multi-sala)
    // ------------------------------------------------------------------

    @Test
    void salaLlenaDejaAlCuartoEnEsperaYLoPromueveAlSalirAlguien() throws Exception {
        GameServer server = servidor(configMulti(4, 10_000));
        try (FakeClient ana = FakeClient.connect(server.port());
                FakeClient bob = FakeClient.connect(server.port());
                FakeClient cal = FakeClient.connect(server.port());
                FakeClient dan = FakeClient.connect(server.port())) {
            ana.join(Protocol.VERSION, "Ana", CLAVE);
            bob.join(Protocol.VERSION, "Bob", CLAVE);
            cal.join(Protocol.VERSION, "Cal", CLAVE);
            dan.join(Protocol.VERSION, "Dan", CLAVE);

            ana.send(new QuickPlay());
            String sala = ((RoomJoined) ana.readUntil(MessageType.ROOM_JOINED)).code();
            bob.send(new QuickPlay());
            bob.readUntil(MessageType.ROOM_JOINED);
            cal.send(new QuickPlay());
            cal.readUntil(MessageType.ROOM_JOINED);

            // Sala llena: Dan recibe SALA_LLENA y queda esperando un puesto.
            dan.send(new JoinRoom(sala));
            ErrorMsg err = (ErrorMsg) dan.readUntil(MessageType.ERROR_MSG);
            assertEquals(ErrorCode.SALA_LLENA, err.code());

            // Ana sale: el waiter (Dan) es promovido a puesto.
            ana.send(new Leave());
            RoomJoined joDan = (RoomJoined) dan.readUntil(MessageType.ROOM_JOINED);
            assertEquals(sala, joDan.code(), "el que esperaba entra al liberarse el puesto");
        } finally {
            server.stop();
        }
    }

    // ------------------------------------------------------------------
    // Salas en partida (doc 15 §2)
    // ------------------------------------------------------------------

    @Test
    void salaEnPartidaRechazaEntradasYRevanchas() throws Exception {
        GameServer server = servidor(configMulti(4, 10_000));
        try (FakeClient ana = FakeClient.connect(server.port());
                FakeClient bob = FakeClient.connect(server.port());
                FakeClient cal = FakeClient.connect(server.port());
                FakeClient dan = FakeClient.connect(server.port())) {
            ana.join(Protocol.VERSION, "Ana", CLAVE);
            bob.join(Protocol.VERSION, "Bob", CLAVE);
            cal.join(Protocol.VERSION, "Cal", CLAVE);
            dan.join(Protocol.VERSION, "Dan", CLAVE);

            ana.send(new QuickPlay());
            String sala = ((RoomJoined) ana.readUntil(MessageType.ROOM_JOINED)).code();
            bob.send(new QuickPlay());
            bob.readUntil(MessageType.ROOM_JOINED);
            cal.send(new QuickPlay());
            cal.readUntil(MessageType.ROOM_JOINED);

            ana.send(new ReadyToggle(true));
            bob.send(new ReadyToggle(true));
            cal.send(new ReadyToggle(true));
            MatchStart start = (MatchStart) ana.readUntil(MessageType.MATCH_START);
            assertNotNull(start);
            bob.readUntil(MessageType.MATCH_START);
            cal.readUntil(MessageType.MATCH_START);

            // Dan intenta entrar: la sala ya empezó.
            dan.send(new JoinRoom(sala));
            ErrorMsg err = (ErrorMsg) dan.readUntil(MessageType.ERROR_MSG);
            assertEquals(ErrorCode.SALA_EN_PARTIDA, err.code());

            // La sala en partida se VE en la lista (estado), pero no es unible.
            dan.send(new ListRooms());
            RoomList lista = (RoomList) dan.readUntil(MessageType.ROOM_LIST);
            assertEquals(1, lista.rooms().size());
            assertEquals(RoomState.IN_MATCH, lista.rooms().get(0).state());
            assertFalse(lista.rooms().get(0).joinable(), "en partida: no admite entradas");

            // Revancha en partida: error claro.
            ana.send(new Rematch());
            err = (ErrorMsg) ana.readUntil(MessageType.ERROR_MSG);
            assertEquals(ErrorCode.SALA_EN_PARTIDA, err.code());
        } finally {
            server.stop();
        }
    }

    @Test
    void revanchaArrancaLaCuentaCuandoTodosLaPiden() throws Exception {
        GameServer server = servidor(configMulti(4, 10_000));
        try (FakeClient ana = FakeClient.connect(server.port());
                FakeClient bob = FakeClient.connect(server.port());
                FakeClient cal = FakeClient.connect(server.port())) {
            ana.join(Protocol.VERSION, "Ana", CLAVE);
            bob.join(Protocol.VERSION, "Bob", CLAVE);
            cal.join(Protocol.VERSION, "Cal", CLAVE);

            ana.send(new QuickPlay());
            ana.readUntil(MessageType.ROOM_JOINED);
            bob.send(new QuickPlay());
            bob.readUntil(MessageType.ROOM_JOINED);
            cal.send(new QuickPlay());
            cal.readUntil(MessageType.ROOM_JOINED);

            // Dos listos por la vía normal; el tercero pide revancha.
            ana.send(new ReadyToggle(true));
            bob.send(new ReadyToggle(true));
            cal.send(new Rematch());

            // Los tres reciben el inicio: la revancha completó el "todos listos".
            assertNotNull(ana.readUntil(MessageType.MATCH_START));
            assertNotNull(bob.readUntil(MessageType.MATCH_START));
            assertNotNull(cal.readUntil(MessageType.MATCH_START));
        } finally {
            server.stop();
        }
    }

    // ------------------------------------------------------------------
    // Topes y cooldown (doc 15 §7)
    // ------------------------------------------------------------------

    @Test
    void alLlenarElTopeDeSalasSeDevuelveServidorLleno() throws Exception {
        GameServer server = servidor(configMulti(2, 10_000));
        try (FakeClient ana = FakeClient.connect(server.port());
                FakeClient bob = FakeClient.connect(server.port());
                FakeClient cal = FakeClient.connect(server.port())) {
            ana.join(Protocol.VERSION, "Ana", CLAVE);
            bob.join(Protocol.VERSION, "Bob", CLAVE);
            cal.join(Protocol.VERSION, "Cal", CLAVE);

            ana.send(new CreateRoom(RoomVisibility.PUBLIC));
            ana.readUntil(MessageType.ROOM_JOINED);
            bob.send(new CreateRoom(RoomVisibility.PUBLIC));
            bob.readUntil(MessageType.ROOM_JOINED);

            cal.send(new CreateRoom(RoomVisibility.PUBLIC));
            ErrorMsg err = (ErrorMsg) cal.readUntil(MessageType.ERROR_MSG);
            assertEquals(ErrorCode.SERVIDOR_LLENO, err.code(),
                    "maxRooms=2 ocupadas: la tercera creación no cabe");
        } finally {
            server.stop();
        }
    }

    @Test
    void crearDosSalasSeguidasDaDemasiadasSolicitudes() throws Exception {
        GameServer server = servidor(configMulti(4, 10_000));
        try (FakeClient ana = FakeClient.connect(server.port())) {
            ana.join(Protocol.VERSION, "Ana", CLAVE);

            ana.send(new CreateRoom(RoomVisibility.PUBLIC));
            ana.readUntil(MessageType.ROOM_JOINED);
            // Ana sale de su sala (queda libre el puesto) e intenta crear otra
            // al instante: el cooldown de 5 s por conexión la frena.
            ana.send(new Leave());
            ana.send(new CreateRoom(RoomVisibility.PUBLIC));
            ErrorMsg err = (ErrorMsg) ana.readUntil(MessageType.ERROR_MSG);
            assertEquals(ErrorCode.DEMASIADAS_SOLICITUDES, err.code());
        } finally {
            server.stop();
        }
    }

    // ------------------------------------------------------------------
    // Dos partidas simultáneas separadas (doc 15 §1)
    // ------------------------------------------------------------------

    @Test
    void seisClientesDosSalasJueganPartidasSeparadas() throws Exception {
        GameServer server = servidor(configMulti(4, 10_000));
        try (FakeClient ana = FakeClient.connect(server.port());
                FakeClient bob = FakeClient.connect(server.port());
                FakeClient cal = FakeClient.connect(server.port());
                FakeClient dan = FakeClient.connect(server.port());
                FakeClient erin = FakeClient.connect(server.port());
                FakeClient fausto = FakeClient.connect(server.port())) {
            int idAna = ana.join(Protocol.VERSION, "Ana", CLAVE);
            int idBob = bob.join(Protocol.VERSION, "Bob", CLAVE);
            int idCal = cal.join(Protocol.VERSION, "Cal", CLAVE);
            int idDan = dan.join(Protocol.VERSION, "Dan", CLAVE);
            erin.join(Protocol.VERSION, "Erin", CLAVE);
            fausto.join(Protocol.VERSION, "Fausto", CLAVE);

            // Sala 1: Ana, Bob y Cal por rápida.
            ana.send(new QuickPlay());
            String sala1 = ((RoomJoined) ana.readUntil(MessageType.ROOM_JOINED)).code();
            bob.send(new QuickPlay());
            bob.readUntil(MessageType.ROOM_JOINED);
            cal.send(new QuickPlay());
            cal.readUntil(MessageType.ROOM_JOINED);

            // Sala 2: Dan crea y Erin y Fausto entran por código.
            dan.send(new CreateRoom(RoomVisibility.PUBLIC));
            String sala2 = ((RoomJoined) dan.readUntil(MessageType.ROOM_JOINED)).code();
            assertNotEquals(sala1, sala2);
            erin.send(new JoinRoom(sala2));
            erin.readUntil(MessageType.ROOM_JOINED);
            fausto.send(new JoinRoom(sala2));
            fausto.readUntil(MessageType.ROOM_JOINED);

            assertEquals(2, server.manager().roomCount(), "exactamente dos salas vivas");
            assertEquals(3, server.manager().roomByCode(sala1).seatedCount());
            assertEquals(3, server.manager().roomByCode(sala2).seatedCount());

            // Cada sala arranca su propia partida con su propio anfitrión.
            ana.send(new ReadyToggle(true));
            bob.send(new ReadyToggle(true));
            cal.send(new ReadyToggle(true));
            dan.send(new ReadyToggle(true));
            erin.send(new ReadyToggle(true));
            fausto.send(new ReadyToggle(true));

            MatchStart start1 = (MatchStart) ana.readUntil(MessageType.MATCH_START);
            MatchStart start2 = (MatchStart) dan.readUntil(MessageType.MATCH_START);
            assertEquals(idAna, start1.hostId(), "el anfitrión de la sala 1 es Ana");
            assertEquals(idDan, start2.hostId(), "el anfitrión de la sala 2 es Dan");

            // Los snapshots de Ana solo llevan héroes de su sala (no se mezclan).
            ana.send(new MoveIntent(MoveIntent.NORTH_BIT, 1));
            Snapshot snap = null;
            long fin = System.currentTimeMillis() + 3000;
            while (snap == null && System.currentTimeMillis() < fin) {
                Message m = ana.readWithin(500);
                if (m instanceof Snapshot s) {
                    snap = s;
                }
            }
            assertNotNull(snap, "Ana recibe snapshots de su partida");
            assertEquals(3, snap.heroes().size(), "la partida de Ana tiene 3 héroes, no 6");
            for (Snapshot.SnapshotHero heroe : snap.heroes()) {
                assertTrue(heroe.id() == idAna || heroe.id() == idBob || heroe.id() == idCal,
                        "héroe ajeno en el snapshot de Ana: " + heroe.id());
            }
        } finally {
            server.stop();
        }
    }

    @Test
    void laCaidaDeUnClienteNoAfectaALaOtraSala() throws Exception {
        GameServer server = servidor(configMulti(4, 10_000));
        FakeClient ana = FakeClient.connect(server.port());
        FakeClient bob = FakeClient.connect(server.port());
        FakeClient cal = FakeClient.connect(server.port());
        FakeClient dan = FakeClient.connect(server.port());
        try {
            ana.join(Protocol.VERSION, "Ana", CLAVE);
            bob.join(Protocol.VERSION, "Bob", CLAVE);
            cal.join(Protocol.VERSION, "Cal", CLAVE);
            dan.join(Protocol.VERSION, "Dan", CLAVE);

            ana.send(new QuickPlay());
            String sala = ((RoomJoined) ana.readUntil(MessageType.ROOM_JOINED)).code();
            bob.send(new QuickPlay());
            bob.readUntil(MessageType.ROOM_JOINED);
            cal.send(new QuickPlay());
            cal.readUntil(MessageType.ROOM_JOINED);

            ana.send(new ReadyToggle(true));
            bob.send(new ReadyToggle(true));
            cal.send(new ReadyToggle(true));
            ana.readUntil(MessageType.MATCH_START);
            bob.readUntil(MessageType.MATCH_START);
            cal.readUntil(MessageType.MATCH_START);

            // Dan está en el menú de salas (sin sala): ve la partida en curso.
            dan.send(new ListRooms());
            RoomList lista = (RoomList) dan.readUntil(MessageType.ROOM_LIST);
            assertEquals(1, lista.rooms().size());
            assertEquals(sala, lista.rooms().get(0).code());

            // Ana se cae: la partida de Bob y Cal sigue (su héroe queda
            // dormido), y la conexión de Dan (fuera de partida) sigue viva.
            ana.close();
            Snapshot vivo = null;
            long fin = System.currentTimeMillis() + 3000;
            while (vivo == null && System.currentTimeMillis() < fin) {
                Message m = bob.readWithin(500);
                if (m instanceof Snapshot s) {
                    vivo = s;
                }
            }
            assertNotNull(vivo, "la partida sigue transmitiendo snapshots tras la caída");
            dan.send(new Ping(123L));
            Pong pong = (Pong) dan.readUntil(MessageType.PONG);
            assertEquals(123L, pong.timestamp());
        } finally {
            ana.close();
            server.stop();
        }
    }

    // ------------------------------------------------------------------
    // Cierre de sala vacía en multi-sala: el código queda libre (15 §3)
    // ------------------------------------------------------------------

    @Test
    void laSalaVaciaSeRetiraDelRegistroYElCodigoQuedaLibre() throws Exception {
        GameServer server = servidor(configMulti(4, 400));
        try (FakeClient ana = FakeClient.connect(server.port());
                FakeClient bob = FakeClient.connect(server.port())) {
            ana.join(Protocol.VERSION, "Ana", CLAVE);
            bob.join(Protocol.VERSION, "Bob", CLAVE);

            ana.send(new CreateRoom(RoomVisibility.PUBLIC));
            String sala = ((RoomJoined) ana.readUntil(MessageType.ROOM_JOINED)).code();
            assertEquals(1, server.manager().roomCount());

            // Ana se va: la sala queda vacía y a los 400 ms se cierra y se
            // retira del registro (en multi-sala el código NO se re-abre).
            ana.send(new Leave());
            esperarHasta(() -> server.manager().roomCount() == 0, 3000);
            assertEquals(0, server.manager().roomCount(),
                    "la sala vacía se retiró del registro");

            // La lista de públicas ya no la muestra.
            bob.send(new ListRooms());
            RoomList lista = (RoomList) bob.readUntil(MessageType.ROOM_LIST);
            assertTrue(lista.rooms().isEmpty(), "sin salas públicas");

            // Y se puede crear una sala nueva (el registro aceptó el retiro).
            bob.send(new CreateRoom(RoomVisibility.PUBLIC));
            bob.readUntil(MessageType.ROOM_JOINED);
            assertEquals(1, server.manager().roomCount());
        } finally {
            server.stop();
        }
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    private static void esperarHasta(java.util.function.BooleanSupplier condition, long timeoutMillis)
            throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMillis;
        while (!condition.getAsBoolean() && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
    }
}