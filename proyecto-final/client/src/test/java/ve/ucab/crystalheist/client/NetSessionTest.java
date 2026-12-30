package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.net.ErrorCode;
import ve.ucab.crystalheist.net.ErrorMsg;
import ve.ucab.crystalheist.net.EventKind;
import ve.ucab.crystalheist.net.GameEventMsg;
import ve.ucab.crystalheist.net.Hello;
import ve.ucab.crystalheist.net.HelloAccepted;
import ve.ucab.crystalheist.net.HeroState;
import ve.ucab.crystalheist.net.Leave;
import ve.ucab.crystalheist.net.MatchEnd;
import ve.ucab.crystalheist.net.MatchStart;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.Pong;
import ve.ucab.crystalheist.net.Protocol;
import ve.ucab.crystalheist.net.ProtocolException;
import ve.ucab.crystalheist.net.RoomJoined;
import ve.ucab.crystalheist.net.RoomList;
import ve.ucab.crystalheist.net.RoomInfo;
import ve.ucab.crystalheist.net.RoomState;
import ve.ucab.crystalheist.net.RoomUpdate;
import ve.ucab.crystalheist.net.RoomVisibility;
import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.Mutator;
import ve.ucab.crystalheist.net.Snapshot;
import ve.ucab.crystalheist.net.QuickPlay;
import ve.ucab.crystalheist.net.CreateRoom;
import ve.ucab.crystalheist.net.JoinRoom;
import ve.ucab.crystalheist.net.Rematch;
import ve.ucab.crystalheist.net.ListRooms;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.net.GameMode;
import ve.ucab.crystalheist.net.MapStyle;

/**
 * Tests de la {@link NetSession} (docs/PROMPT-F2.md, fase 3): la máquina
 * de estados se prueba con un {@link NetConnection} falso (cola en
 * memoria) y un reloj inyectable; no hay socket real aquí.
 */
class NetSessionTest {

    /** Canal falso: cola de mensajes a leer y registro de lo escrito. */
    static final class FakeConnection implements NetConnection {

        private final Queue<Message> toRead = new ConcurrentLinkedQueue<>();
        private final List<Message> written = new java.util.concurrent.CopyOnWriteArrayList<>();
        private final AtomicReference<Exception> readFailure = new AtomicReference<>();
        private final java.util.concurrent.atomic.AtomicInteger delivered =
                new java.util.concurrent.atomic.AtomicInteger();
        private volatile boolean closed;
        private volatile boolean eof;

        /** Mensajes que el hilo lector ya consumió. */
        int delivered() {
            return delivered.get();
        }

        void enqueue(Message message) {
            toRead.add(message);
        }

        void failNextRead(Exception failure) {
            readFailure.set(failure);
        }

        void endOfStream() {
            eof = true;
        }

        List<Message> written() {
            return written;
        }

        @Override
        public Message read() throws IOException, ProtocolException {
            // bloquea hasta que llegue algo, el flujo termine o el canal muera
            while (!closed) {
                Message message = toRead.poll();
                if (message != null) {
                    delivered.incrementAndGet();
                    return message;
                }
                Exception failure = readFailure.getAndSet(null);
                if (failure instanceof IOException io) {
                    throw io;
                }
                if (failure instanceof ProtocolException pe) {
                    throw pe;
                }
                if (eof) {
                    return null;
                }
                try {
                    Thread.sleep(2);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            }
            return null;
        }

        @Override
        public void write(Message message) throws IOException {
            written.add(message);
        }

        @Override
        public void close() {
            closed = true;
        }

        boolean wasClosed() {
            return closed;
        }
    }

    /** Espera (tope 5 s) hasta que la condición se cumpla o el test falle. */
    private static void await(BooleanSupplier condition) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("condición no se cumplió a tiempo");
            }
            try {
                Thread.sleep(2);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private static NetSession nueva(FakeConnection canal) {
        return new NetSession(NetSession.factoryOf(canal), "localhost", 5555, "Ana", "clave",
                () -> 0L);
    }

    private static RoomUpdate salaAbierta(int id, String nombre, boolean listo) {
        return new RoomUpdate("ABCD",
                List.of(new RoomUpdate.RoomPlayer(id, nombre, id - 1,
                        HeroClass.SHOOTER, listo, true)),
                MapStyle.LABERINTO, GameMode.EXTRACCION, RoomState.OPEN, 777L,
                RoomVisibility.PUBLIC, Mutator.NONE, Features.DEFAULT);
    }

    @Test
    void alConectarSeEnviaElHelloConNombreYClave() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        await(() -> canal.written().stream().anyMatch(Hello.class::isInstance));
        Hello hello = (Hello) canal.written().get(0);
        assertEquals(Protocol.VERSION, hello.protocolVersion());
        assertEquals("Ana", hello.name());
        assertEquals("clave", hello.serverPassword());
        session.close();
    }

    @Test
    void helloAcceptedAsignaElLocalId() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        canal.enqueue(new HelloAccepted(2, false));
        await(() -> session.localId() == 2);
        assertEquals(2, session.localId());
        session.close();
    }

    @Test
    void roomJoinedPasaALobbyConCodigoYSlot() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        canal.enqueue(new RoomJoined("WXYZ", 1, 2));
        canal.enqueue(salaAbierta(1, "Ana", false));
        await(() -> session.state() == NetSession.State.LOBBY);
        assertEquals(NetSession.State.LOBBY, session.state());
        assertEquals("WXYZ", session.roomCode());
        assertEquals(2, session.slot());
        assertNotNull(session.latestRoomUpdate());
        session.close();
    }

    @Test
    void roomUpdateDeCountdownPasaACountdown() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        canal.enqueue(new RoomJoined("WXYZ", 1, 0));
        canal.enqueue(salaAbierta(1, "Ana", true));
        await(() -> session.state() == NetSession.State.LOBBY);
        canal.enqueue(new RoomUpdate("WXYZ",
                List.of(new RoomUpdate.RoomPlayer(1, "Ana", 0,
                        HeroClass.TANK, true, true)),
                MapStyle.ABIERTO, GameMode.SUPERVIVENCIA, RoomState.COUNTDOWN, 888L,
                RoomVisibility.PUBLIC, Mutator.NONE, Features.DEFAULT));
        await(() -> session.state() == NetSession.State.COUNTDOWN);
        assertEquals(NetSession.State.COUNTDOWN, session.state());
        session.close();
    }

    @Test
    void matchStartPasaAMatchYGuardaElMapa() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        canal.enqueue(new RoomJoined("WXYZ", 1, 0));
        canal.enqueue(salaAbierta(1, "Ana", true));
        MatchStart start = new MatchStart(12345L, MapStyle.LABERINTO, 4, 2,
                new byte[] {0, 1, 2, 0, 0, 0, 1, 0},
                new MatchStart.Cell(1, 0), List.of(), List.of(), 1, Features.DEFAULT, Mutator.NONE);
        await(() -> session.state() == NetSession.State.LOBBY);
        canal.enqueue(start);
        await(() -> session.state() == NetSession.State.MATCH);
        assertEquals(NetSession.State.MATCH, session.state());
        assertEquals(start, session.matchStart());
        session.close();
    }

    @Test
    void losSnapshotsLleganAlBuffer() {
        FakeConnection canal = new FakeConnection();
        long[] reloj = {1000};
        NetSession session = new NetSession(NetSession.factoryOf(canal), "localhost", 5555,
                "Ana", "", () -> reloj[0]);
        canal.enqueue(new Snapshot(1L,
                List.of(new Snapshot.SnapshotHero(1, (short) 100, (short) 50,
                        (short) 100, true, HeroState.ACTIVE, HeroClass.SHOOTER, 0, 0, 0)),
                List.of(),
                List.of()));
        await(() -> !session.snapshotBuffer().isEmpty());
        reloj[0] = 1050;
        SnapshotBuffer.Sample sample = session.snapshotBuffer().sample(reloj[0], 100);
        assertNotNull(sample);
        assertEquals(10.0f, sample.heroes().get(0).x(), 0.001f);
        session.close();
    }

    @Test
    void losEventosSeDrenanEnOrdenYSoloUnaVez() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        canal.enqueue(GameEventMsg.heroDamaged(1, 10));
        canal.enqueue(GameEventMsg.blockDestroyed(3, 2));
        await(() -> canal.delivered() >= 2);
        // el segundo evento puede estar aún en el handle del hilo lector
        List<GameEventMsg> eventos = new java.util.ArrayList<>();
        await(() -> {
            eventos.addAll(session.drainEvents());
            return eventos.size() >= 2;
        });
        assertEquals(2, eventos.size());
        assertEquals(EventKind.HERO_DAMAGED, eventos.get(0).kind());
        assertEquals(EventKind.BLOCK_DESTROYED, eventos.get(1).kind());
        assertTrue(session.drainEvents().isEmpty(), "el segundo drenado está vacío");
        session.close();
    }

    @Test
    void elPongMideLatenciaConElRelojInyectado() {
        FakeConnection canal = new FakeConnection();
        long[] reloj = {1000};
        NetSession session = new NetSession(NetSession.factoryOf(canal), "localhost", 5555,
                "Ana", "", () -> reloj[0]);
        canal.enqueue(new Pong(950L));
        await(() -> session.pingMillis() >= 0);
        assertEquals(50, session.pingMillis());
        session.close();
    }

    @Test
    void elErrorMsgDejaMensajeDescriptivoParaLaPantalla() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        canal.enqueue(new ErrorMsg(ErrorCode.SALA_LLENA));
        await(() -> session.errorMessage() != null);
        assertEquals(NetSession.describeError(ErrorCode.SALA_LLENA), session.errorMessage());
        assertTrue(session.errorMessage().contains("llena"), "mensaje claro para el jugador");
        session.close();
    }

    @Test
    void elMatchEndSeGuarda() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        MatchEnd end = new MatchEnd(1, List.of(
                new MatchEnd.PlayerResult(1, 0, 10, 0, 0, 0)));
        canal.enqueue(end);
        await(() -> session.matchEnd() != null);
        assertEquals(1, session.matchEnd().winnerId());
        session.close();
    }

    /** Lleva la sesión hasta MATCH (lobby → MatchStart), como en partida real. */
    private static NetSession sesionEnMatch(FakeConnection canal) {
        NetSession session = nueva(canal);
        canal.enqueue(new RoomJoined("WXYZ", 1, 0));
        canal.enqueue(salaAbierta(1, "Ana", true));
        await(() -> session.state() == NetSession.State.LOBBY);
        canal.enqueue(new MatchStart(12345L, MapStyle.LABERINTO, 4, 2,
                new byte[] {0, 1, 2, 0, 0, 0, 1, 0},
                new MatchStart.Cell(1, 0), List.of(), List.of(), 1, Features.DEFAULT, Mutator.NONE));
        await(() -> session.state() == NetSession.State.MATCH);
        return session;
    }

    // F3 fase 5 (RF-21): el MatchEnd pasa la sesión a GAME_OVER y la sala
    // reabierta (RoomUpdate OPEN, que llega justo después por TCP) NO pisa
    // la pantalla de ganador hasta que el jugador la descarta.

    @Test
    void elMatchEndPasaAGameOverYLaSalaReabiertaNoLoPisa() {
        FakeConnection canal = new FakeConnection();
        NetSession session = sesionEnMatch(canal);
        canal.enqueue(new MatchEnd(1, List.of(
                new MatchEnd.PlayerResult(1, 0, 10, 0, 0, 0),
                new MatchEnd.PlayerResult(2, 0, 4, 0, 0, 0))));
        await(() -> session.state() == NetSession.State.GAME_OVER);
        assertNotNull(session.matchEnd());
        // El servidor cierra el encuentro y reabre la sala: el update llega
        // después del MatchEnd y no debe sacarnos de GAME_OVER. Semilla
        // distinta (999) para saber que este update ya fue procesado.
        canal.enqueue(new RoomUpdate("WXYZ",
                List.of(new RoomUpdate.RoomPlayer(1, "Ana", 0,
                        HeroClass.SHOOTER, false, true)),
                MapStyle.LABERINTO, GameMode.EXTRACCION, RoomState.OPEN, 999L,
                RoomVisibility.PUBLIC, Mutator.NONE, Features.DEFAULT));
        await(() -> {
            RoomUpdate u = session.latestRoomUpdate();
            return u != null && u.seed() == 999L;
        });
        assertEquals(NetSession.State.GAME_OVER, session.state(),
                "GAME_OVER es pegajoso: el RoomUpdate(OPEN) no lo pisa");
        session.close();
    }

    @Test
    void dismissGameOverVuelveAlLobby() {
        FakeConnection canal = new FakeConnection();
        NetSession session = sesionEnMatch(canal);
        canal.enqueue(new MatchEnd(MatchEnd.NO_WINNER, List.of()));
        await(() -> session.state() == NetSession.State.GAME_OVER);
        session.dismissGameOver();
        assertEquals(NetSession.State.LOBBY, session.state(),
                "al descartar la pantalla se vuelve al lobby para revancha");
        session.close();
    }

    @Test
    void elGameOverSoloSeAlcanzaDesdeMatch() {
        // Caso que viola la máquina: un MatchEnd fuera de partida (p.ej. en
        // el lobby) no debe abrir la pantalla de ganador.
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        canal.enqueue(new RoomJoined("WXYZ", 1, 0));
        canal.enqueue(salaAbierta(1, "Ana", false));
        await(() -> session.state() == NetSession.State.LOBBY);
        canal.enqueue(new MatchEnd(1, List.of()));
        await(() -> session.matchEnd() != null);
        assertEquals(NetSession.State.LOBBY, session.state(),
                "fuera de MATCH el MatchEnd no abre GAME_OVER");
        session.close();
    }

    @Test
    void siNoSePuedeConectarQuedaDesconectadoConMensaje() {
        NetSession session = new NetSession(() -> {
            throw new IOException("rechazado");
        }, "localhost", 5555, "Ana", "", () -> 0L);
        await(() -> session.state() == NetSession.State.DISCONNECTED);
        assertEquals(NetSession.State.DISCONNECTED, session.state());
        assertNotNull(session.errorMessage());
        assertTrue(session.errorMessage().contains("localhost"));
        session.close();
    }

    @Test
    void cuandoElServidorCierraElCanalQuedaDesconectado() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        canal.enqueue(new HelloAccepted(1, false));
        await(() -> session.localId() == 1);
        canal.endOfStream();
        await(() -> session.state() == NetSession.State.DISCONNECTED);
        assertEquals(NetSession.State.DISCONNECTED, session.state());
        session.close();
    }

    @Test
    void unaExcepcionDeProtocoloDejaMensajePropio() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        canal.enqueue(new HelloAccepted(1, false));
        await(() -> session.localId() == 1);
        canal.failNextRead(new ProtocolException("framing inválido"));
        await(() -> session.state() == NetSession.State.DISCONNECTED);
        assertEquals(NetSession.State.DISCONNECTED, session.state());
        assertNotNull(session.errorMessage());
        assertTrue(session.errorMessage().toLowerCase().contains("protocolo"));
        session.close();
    }

    @Test
    void closeEsIdempotenteYEnviaLeave() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        await(() -> !canal.written().isEmpty());
        session.close();
        session.close();
        assertTrue(canal.wasClosed(), "el canal se cierra");
        assertTrue(canal.written().stream().anyMatch(Leave.class::isInstance),
                "se envía Leave al cerrar");
        assertEquals(NetSession.State.DISCONNECTED, session.state());
        session.send(new HelloAccepted(1, false)); // no debe lanzar
        assertTrue(session.isClosed());
    }

    @Test
    void sendSinConectarNoFalla() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        session.close();
        session.send(new Hello(Protocol.VERSION, "Ana", ""));
        assertEquals(NetSession.State.DISCONNECTED, session.state());
    }

    @Test
    void describeErrorCubreTodosLosCodos() {
        for (ErrorCode code : ErrorCode.values()) {
            assertNotNull(NetSession.describeError(code));
            assertFalse(NetSession.describeError(code).isBlank());
        }
    }

    /** Cuando el anfitrión cierra el servidor embebido, el jugador lo entiende. */
    @Test
    void servidorCerradoSeExplicaComoQueElAnfitrionCierroLaPartida() {
        assertEquals("El anfitrión cerró la partida",
                NetSession.describeError(ErrorCode.SERVIDOR_CERRADO));
    }

    // ------------------------------------------------------------------
    // F3 fase 7: menú de salas (ROOM_MENU), peticiones y leaveRoom
    // ------------------------------------------------------------------

    @Test
    void helloAcceptedLlevaAlMenuDeSalas() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        canal.enqueue(new HelloAccepted(2, false));
        await(() -> session.state() == NetSession.State.ROOM_MENU);
        assertEquals(NetSession.State.ROOM_MENU, session.state(),
                "tras el HelloAccepted en multi-sala el cliente elige sala");
        assertEquals(2, session.localId());
        session.close();
    }

    @Test
    void roomJoinedDesdeElMenuPasaALobby() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        canal.enqueue(new HelloAccepted(1, false));
        await(() -> session.state() == NetSession.State.ROOM_MENU);
        canal.enqueue(new RoomJoined("KQTR", 1, 0));
        await(() -> session.state() == NetSession.State.LOBBY);
        assertEquals(NetSession.State.LOBBY, session.state());
        assertEquals("KQTR", session.roomCode());
        session.close();
    }

    @Test
    void leaveRoomVuelveAlMenuYLimpiaElCodigo() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        canal.enqueue(new RoomJoined("KQTR", 1, 0));
        await(() -> session.state() == NetSession.State.LOBBY);

        session.leaveRoom();

        assertEquals(NetSession.State.ROOM_MENU, session.state(),
                "leaveRoom devuelve al menú de salas");
        assertEquals("", session.roomCode(), "el código se limpia");
        assertEquals(-1, session.slot(), "el slot se libera");
        assertTrue(canal.written().stream().anyMatch(Leave.class::isInstance),
                "se envía Leave al servidor");
        session.close();
    }

    @Test
    void roomUpdateRancioTrasLeaveNoResucitaElLobby() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        canal.enqueue(new RoomJoined("KQTR", 1, 0));
        await(() -> session.state() == NetSession.State.LOBBY);
        session.leaveRoom();
        assertEquals(NetSession.State.ROOM_MENU, session.state());

        // El servidor difunde el RoomUpdate de la sala (puesto liberado) justo
        // después del Leave: con roomCode vacío, la guarda evita que vuelva
        // al lobby (semilla 999 prueba que el update sí se procesó).
        canal.enqueue(new RoomUpdate("KQTR",
                List.of(new RoomUpdate.RoomPlayer(1, "Ana", 0,
                        HeroClass.SHOOTER, false, true)),
                MapStyle.LABERINTO, GameMode.EXTRACCION, RoomState.OPEN, 999L,
                RoomVisibility.PUBLIC, Mutator.NONE, Features.DEFAULT));
        await(() -> {
            RoomUpdate u = session.latestRoomUpdate();
            return u != null && u.seed() == 999L;
        });
        assertEquals(NetSession.State.ROOM_MENU, session.state(),
                "un RoomUpdate rancio tras leaveRoom no resucita el lobby");
        session.close();
    }

    @Test
    void gameOverPuedeSalirAlMenuDeSalas() {
        FakeConnection canal = new FakeConnection();
        NetSession session = sesionEnMatch(canal);
        canal.enqueue(new MatchEnd(MatchEnd.NO_WINNER, List.of()));
        await(() -> session.state() == NetSession.State.GAME_OVER);
        session.leaveRoom();
        assertEquals(NetSession.State.ROOM_MENU, session.state(),
                "«Salir» en la pantalla de fin vuelve al menú de salas");
        session.close();
    }

    @Test
    void lasPeticionesDeSalanEnvianSusMensajes() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        canal.enqueue(new HelloAccepted(1, false));
        await(() -> session.state() == NetSession.State.ROOM_MENU);

        session.requestQuickPlay();
        session.requestCreateRoom(RoomVisibility.PRIVATE);
        session.requestJoinRoom("kqtr");
        session.requestListRooms();
        session.requestRematch();

        assertTrue(canal.written().stream().anyMatch(QuickPlay.class::isInstance));
        assertTrue(canal.written().stream()
                .anyMatch(m -> m instanceof CreateRoom c && c.visibility() == RoomVisibility.PRIVATE));
        assertTrue(canal.written().stream()
                .anyMatch(m -> m instanceof JoinRoom j && j.code().equals("kqtr")));
        assertTrue(canal.written().stream().anyMatch(ListRooms.class::isInstance));
        assertTrue(canal.written().stream().anyMatch(Rematch.class::isInstance));
        session.close();
    }

    @Test
    void roomListSeGuardaParaElMenu() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        canal.enqueue(new HelloAccepted(1, false));
        await(() -> session.state() == NetSession.State.ROOM_MENU);
        assertTrue(session.latestRoomList().isEmpty(), "sin pedir: lista vacía");

        canal.enqueue(new RoomList(List.of(
                new RoomInfo("KQTR", 2, 3, MapStyle.LABERINTO, RoomState.OPEN),
                new RoomInfo("ZZZZ", 3, 3, MapStyle.CRUCES, RoomState.IN_MATCH))));
        await(() -> session.latestRoomList().size() == 2);
        assertEquals("KQTR", session.latestRoomList().get(0).code());
        assertTrue(session.latestRoomList().get(0).joinable());
        assertFalse(session.latestRoomList().get(1).joinable(), "en partida: no unible");
        session.close();
    }

    @Test
    void clearErrorBorraElMensajePendiente() {
        FakeConnection canal = new FakeConnection();
        NetSession session = nueva(canal);
        canal.enqueue(new ErrorMsg(ErrorCode.SALA_NO_EXISTE));
        await(() -> session.errorMessage() != null);
        session.clearError();
        assertNull(session.errorMessage(), "clearError borra el error viejo");
        session.close();
    }

    // F4 fase 8 (M8): el cliente captura AWARDS_COMPUTED en un campo aparte
    // —la cola de eventos se drena en MATCH y este evento puede llegar justo
    // antes del GAME_OVER— y lo descarga al empezar otra partida (sin
    // títulos rancios en la pantalla de fin).

    /** Caso que cumple: el premio llega antes del MatchEnd y sigue
     *  disponible cuando la vista pinta GAME_OVER. */
    @Test
    void losPremiosSeCapturanAntesDelMatchEndYPersistenEnGameOver() {
        FakeConnection canal = new FakeConnection();
        NetSession session = sesionEnMatch(canal);
        assertTrue(session.awards().isEmpty(), "sin premios al empezar la partida");
        canal.enqueue(GameEventMsg.awardsComputed(List.of(new GameEventMsg.Award(1, 0))));
        canal.enqueue(new MatchEnd(1, List.of(new MatchEnd.PlayerResult(1, 0, 10, 0, 0, 0))));
        await(() -> session.state() == NetSession.State.GAME_OVER);
        assertEquals(1, session.awards().size(),
                "el premio capturado sigue disponible en la pantalla de fin");
        assertEquals(1, session.awards().get(0).heroId());
        assertEquals(0, session.awards().get(0).titleCode());
        session.close();
    }

    /** Caso que la viola: sin captura aparte el evento se perdería al pasar
     *  a GAME_OVER (la cola de eventos solo se drena en MATCH); y sin
     *  descarga al reiniciar, la otra partida pintaría títulos rancios. */
    @Test
    void losPremiosSeDescartanAlEmpezarOtraPartida() {
        FakeConnection canal = new FakeConnection();
        NetSession session = sesionEnMatch(canal);
        canal.enqueue(GameEventMsg.awardsComputed(List.of(new GameEventMsg.Award(1, 0))));
        await(() -> !session.awards().isEmpty());
        // Rematch: un MatchStart nuevo descarta los títulos de la partida
        // anterior aunque el servidor traiga awards apagado. Se espera por
        // la semilla nueva (la sesión ya estaba en MATCH: esperar por el
        // estado pasaría antes de procesar el mensaje).
        canal.enqueue(new MatchStart(54321L, MapStyle.LABERINTO, 4, 2,
                new byte[] {0, 1, 2, 0, 0, 0, 1, 0},
                new MatchStart.Cell(1, 0), List.of(), List.of(), 1,
                Features.DEFAULT, Mutator.NONE));
        await(() -> {
            MatchStart ms = session.matchStart();
            return ms != null && ms.seed() == 54321L;
        });
        assertTrue(session.awards().isEmpty(),
                "la pantalla de fin de otra partida no pinta títulos rancios");
        session.close();
    }
}
