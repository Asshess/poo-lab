package ve.ucab.crystalheist.net;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.ability.AbilityType;
import ve.ucab.crystalheist.guard.GuardStateType;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.item.Bonus;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.map.RuleBasedMapGenerator;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Direction;
import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.Mutator;

/**
 * Test de ida y vuelta de cada mensaje del protocolo (doc 04 §9):
 * {@code encode → decode} devuelve un objeto igual al original, y el
 * prefijo de longitud del framing coincide con el cuerpo real.
 */
class MessageCodecRoundTripTest {

    /** Codifica y decodifica; devuelve el resultado y comprueba igualdad. */
    private static Message roundTrip(Message original) throws IOException, ProtocolException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bos);
        MessageCodec.write(original, out);
        out.flush();
        byte[] wire = bos.toByteArray();
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(wire));
        Message decoded = MessageCodec.read(in);
        assertEquals(original, decoded, "el mensaje decodificado debe ser igual al original");
        assertNull(MessageCodec.read(in), "tras un mensaje el flujo debe terminar ordenadamente");
        assertEquals(wire.length - 4, readPrefixedLength(wire),
                "el prefijo de longitud debe igualar el cuerpo (tipo + payload)");
        return decoded;
    }

    /** Lee el prefijo de longitud big-endian de los primeros 4 bytes. */
    private static int readPrefixedLength(byte[] wire) {
        return ((wire[0] & 0xFF) << 24) | ((wire[1] & 0xFF) << 16)
                | ((wire[2] & 0xFF) << 8) | (wire[3] & 0xFF);
    }

    @Test
    void helloIdaYVuelta() throws Exception {
        roundTrip(new Hello(Protocol.VERSION, "Ana", "clave"));
    }

    @Test
    void helloAcceptedIdaYVuelta() throws Exception {
        roundTrip(new HelloAccepted(3, false));
        // F4 fase 5 (V6): el flag --dev viaja en el mensaje; ambos valores
        // deben distinguirse en la ida y vuelta.
        roundTrip(new HelloAccepted(3, true));
    }

    @Test
    void roomJoinedIdaYVuelta() throws Exception {
        roundTrip(new RoomJoined("KQTR", 1, 2));
    }

    @Test
    void roomUpdateIdaYVuelta() throws Exception {
        Message original = new RoomUpdate("KQTR",
                List.of(new RoomUpdate.RoomPlayer(1, "Ana", 0, HeroClass.TANK, true, true),
                        new RoomUpdate.RoomPlayer(2, "Luis", 1, null, false, false)),
                MapStyle.LABERINTO, GameMode.EXTRACCION, RoomState.OPEN, 48213L,
                RoomVisibility.PUBLIC, Mutator.NONE, Features.DEFAULT);
        roundTrip(original);
        // F3 fase 7: la visibilidad viaja al final del payload; con PRIVATE
        // el byte cambia y la ida y vuelta debe distinguirlo.
        roundTrip(new RoomUpdate("KQTR", List.of(),
                MapStyle.CRUCES, GameMode.EXTRACCION, RoomState.IN_MATCH, 7L,
                RoomVisibility.PRIVATE, Mutator.NONE, Features.NONE));
        // F4 fase 5 (V6): mutador y features viajan tras la visibilidad, con
        // valores distintivos para cazar cualquier desorden del codec.
        roundTrip(new RoomUpdate("KQTR", List.of(),
                MapStyle.ABIERTO, GameMode.SUPERVIVENCIA, RoomState.COUNTDOWN, 99L,
                RoomVisibility.PUBLIC, Mutator.TURBO, Features.NONE));
    }

    // ------------------------------------------------------------------
    // F3 fase 7: mensajes de salas múltiples
    // ------------------------------------------------------------------

    @Test
    void quickPlayIdaYVuelta() throws Exception {
        roundTrip(new QuickPlay());
    }

    @Test
    void createRoomIdaYVuelta() throws Exception {
        roundTrip(new CreateRoom(RoomVisibility.PUBLIC));
        roundTrip(new CreateRoom(RoomVisibility.PRIVATE));
    }

    @Test
    void joinRoomIdaYVuelta() throws Exception {
        roundTrip(new JoinRoom("KQTR"));
        roundTrip(new JoinRoom("AAAA"));
    }

    @Test
    void listRoomsIdaYVuelta() throws Exception {
        roundTrip(new ListRooms());
    }

    @Test
    void rematchIdaYVuelta() throws Exception {
        roundTrip(new Rematch());
    }

    @Test
    void roomListIdaYVuelta() throws Exception {
        roundTrip(new RoomList(List.of()));
        roundTrip(new RoomList(List.of(
                new RoomInfo("KQTR", 2, 3, MapStyle.LABERINTO, RoomState.OPEN),
                new RoomInfo("ZZZZ", 3, 3, MapStyle.CRUCES, RoomState.IN_MATCH),
                new RoomInfo("ABCD", 0, 3, MapStyle.ABIERTO, RoomState.COUNTDOWN))));
    }

    @Test
    void chooseClassIdaYVuelta() throws Exception {
        roundTrip(new ChooseClass(HeroClass.SABOTEUR));
    }

    @Test
    void readyToggleIdaYVuelta() throws Exception {
        roundTrip(new ReadyToggle(true));
        roundTrip(new ReadyToggle(false));
    }

    @Test
    void configureMatchIdaYVuelta() throws Exception {
        roundTrip(new ConfigureMatch(MapStyle.CRUCES, GameMode.SUPERVIVENCIA));
    }

    @Test
    void matchStartIdaYVuelta() throws Exception {
        byte[] grid = new byte[5 * 3];
        for (int i = 0; i < grid.length; i++) {
            grid[i] = (byte) (i % 4);
        }
        MatchStart original = new MatchStart(987654321L, MapStyle.LABERINTO, 5, 3, grid,
                new MatchStart.Cell(2, 2),
                List.of(new MatchStart.Cell(1, 1), new MatchStart.Cell(3, 1), new MatchStart.Cell(2, 0)),
                List.of(List.of(new MatchStart.Cell(0, 0), new MatchStart.Cell(0, 1)),
                        List.of(),
                        List.of(new MatchStart.Cell(4, 2))),
                1, Features.DEFAULT, Mutator.TURBO);
        roundTrip(original);
        // F4 fase 5 (V6): features y mutador viajan tras el hostId; con
        // valores distintos del caso anterior, la ida y vuelta los conserva.
        roundTrip(new MatchStart(1L, MapStyle.ABIERTO, 5, 3, grid,
                new MatchStart.Cell(0, 0),
                List.of(new MatchStart.Cell(0, 0), new MatchStart.Cell(1, 0), new MatchStart.Cell(2, 0)),
                List.of(List.of(), List.of(), List.of()),
                0, Features.NONE, Mutator.NONE));
    }

    /**
     * Punto (h) de la fase 4: la cuadrícula de un mapa generado de verdad
     * (31 × 19) viaja en {@code MatchStart} y vuelve byte a byte igual.
     */
    @Test
    void matchStartDeMapaGeneradoConservaLaCuadriculaByteAByte() throws Exception {
        WorldMap map = RuleBasedMapGenerator.standard()
                .generate(2026L, ve.ucab.crystalheist.map.MapStyle.LABERINTO).map();
        int cols = map.width();
        int rows = map.height();
        byte[] grid = new byte[cols * rows];
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                grid[row * cols + col] = map.tileAt(col, row).code();
            }
        }
        MatchStart original = new MatchStart(2026L, MapStyle.LABERINTO, cols, rows, grid,
                new MatchStart.Cell(Math.round(map.core().x()), Math.round(map.core().y())),
                List.of(new MatchStart.Cell(Math.round(map.spawn(1).x()), Math.round(map.spawn(1).y())),
                        new MatchStart.Cell(Math.round(map.spawn(2).x()), Math.round(map.spawn(2).y())),
                        new MatchStart.Cell(Math.round(map.spawn(3).x()), Math.round(map.spawn(3).y()))),
                List.of(
                        List.of(new MatchStart.Cell(14, 0), new MatchStart.Cell(15, 0),
                                new MatchStart.Cell(16, 0)),
                        List.of(new MatchStart.Cell(0, 8), new MatchStart.Cell(0, 9),
                                new MatchStart.Cell(0, 10)),
                        List.of(new MatchStart.Cell(30, 8), new MatchStart.Cell(30, 9),
                                new MatchStart.Cell(30, 10))),
                1, Features.DEFAULT, Mutator.NONE);
        MatchStart decoded = (MatchStart) roundTrip(original);
        assertArrayEquals(grid, decoded.grid(),
                "la cuadrícula del MatchStart debe conservarse byte a byte");
    }

    @Test
    void moveIntentIdaYVuelta() throws Exception {
        roundTrip(new MoveIntent(MoveIntent.NORTH_BIT | MoveIntent.EAST_BIT, 42));
        roundTrip(new MoveIntent(0, 0));
    }

    @Test
    void shootIntentIdaYVuelta() throws Exception {
        roundTrip(new ShootIntent(Direction.SOUTH));
        roundTrip(new ShootIntent(Direction.NORTH_EAST));
    }

    @Test
    void abilityIntentIdaYVuelta() throws Exception {
        roundTrip(new AbilityIntent(null));
        roundTrip(new AbilityIntent(Direction.EAST));
    }

    @Test
    void snapshotIdaYVuelta() throws Exception {
        Message original = new Snapshot(1234L,
                // deposited y respawnTicks con valores distintivos: si el
                // codec los escribiera en otro orden, la ida y vuelta fallaría.
                // Fase 4: camouflaged/boosterTicks/superchargeTicks también
                // con valores distintivos por héroe.
                List.of(new Snapshot.SnapshotHero(0, (short) 310, (short) 190, (short) 90, true, HeroState.ACTIVE, HeroClass.SHOOTER, 3, 2, 0, true, (short) 120, (short) 0),
                        new Snapshot.SnapshotHero(1, (short) 100, (short) 200, (short) 0, false, HeroState.DORMANT, HeroClass.TANK, 0, 1, 0, false, (short) 0, (short) 0),
                        new Snapshot.SnapshotHero(2, (short) 50, (short) 50, (short) 77, true, HeroState.DEAD, HeroClass.SABOTEUR, 10, 7, 150, false, (short) 0, (short) 95)),
                List.of(new Snapshot.SnapshotProjectile(1, (short) 320, (short) 191, Direction.EAST),
                        new Snapshot.SnapshotProjectile(2, (short) 100, (short) 100, Direction.SOUTH)),
                // V7 (F4 M5): el tercer cristal viaja con kind=3 (mayor de
                // la sobrecarga); los dos primeros usan el constructor de
                // conveniencia (kind normal = 1).
                List.of(new Snapshot.SnapshotCrystal(7, (short) 155, (short) 260, -1),
                        new Snapshot.SnapshotCrystal(8, (short) 310, (short) 190, 0),
                        new Snapshot.SnapshotCrystal(9, (short) 50, (short) 50, 1,
                                Crystal.KIND_MAYOR)),
                // Fase 3: guardias (uno vivo en Persecución mirando al oeste,
                // uno muerto con hp=0) y trampas activas. Valores distintivos
                // en todos los campos para cazar cualquier desorden del codec.
                // V9 (F4 M7): el primero viaja como sabueso (kind=1) y el
                // segundo como guardia común (constructor de conveniencia).
                List.of(new Snapshot.SnapshotGuard(1, (short) 310, (short) 190, (short) 80, GuardStateType.CHASE, (short) -10, (short) 0, 1),
                        new Snapshot.SnapshotGuard(2, (short) 100, (short) 200, (short) 0, GuardStateType.PATROL, (short) 0, (short) 10)),
                List.of(new Snapshot.SnapshotTrap(3, (short) 5, (short) 6),
                        new Snapshot.SnapshotTrap(4, (short) 12, (short) 30)),
                // Fase 4: bonus sueltos, uno por cada código de tipo.
                List.of(new Snapshot.SnapshotBonus(5, (short) 100, (short) 200, Bonus.CODE_HEALTH),
                        new Snapshot.SnapshotBonus(6, (short) 310, (short) 190, Bonus.CODE_BOOSTER),
                        new Snapshot.SnapshotBonus(7, (short) 50, (short) 50, Bonus.CODE_SUPERCHARGER),
                        new Snapshot.SnapshotBonus(8, (short) 255, (short) 130, Bonus.CODE_CAMOUFLAGE)),
                // V9 (F4 M7, doc 16 §M7): cámaras de seguridad fijas en su
                // muro, con el ángulo actual de su cono en décimas de grado.
                List.of(new Snapshot.SnapshotCamera(10, (short) 65, (short) 35, (short) 2700),
                        new Snapshot.SnapshotCamera(11, (short) 120, (short) 90, (short) 45)));
        roundTrip(original);
        // constructores de conveniencia (fases 2 y 3): misma forma de alambre
        roundTrip(new Snapshot(0L, List.of(), List.of(), List.of()));
        roundTrip(new Snapshot(0L, List.of(), List.of(), List.of(), List.of(), List.of()));
    }

    @Test
    void gameEventIdaYVuelta() throws Exception {
        roundTrip(GameEventMsg.heroDamaged(2, 10));
        roundTrip(GameEventMsg.abilityUsed(1, AbilityType.TANK_SHIELD));
        roundTrip(GameEventMsg.blockDestroyed(3, 4));
        roundTrip(GameEventMsg.wallRejected(2, 5, 6));
        roundTrip(GameEventMsg.wallPlaced(2, 5, 6));
        roundTrip(GameEventMsg.crystalSpawned());
        roundTrip(GameEventMsg.crystalPicked(4));
        roundTrip(GameEventMsg.heroDied(2));
        roundTrip(GameEventMsg.heroRespawned(3));
        roundTrip(GameEventMsg.crystalDropped(1));
        roundTrip(GameEventMsg.crystalDeposited(2));
        // Fase 3: guardias y trampas.
        roundTrip(GameEventMsg.guardAlerted(5, 2));
        roundTrip(GameEventMsg.guardLostTarget(5));
        roundTrip(GameEventMsg.trapPlaced(3, 7, 8));
        roundTrip(GameEventMsg.trapExploded(7, 8));
        // Fase 4: bonus (nacimiento con tipo desde V6; el recogido lleva
        // héroe y tipo para la variante de SFX).
        roundTrip(GameEventMsg.bonusSpawned(Bonus.CODE_HEALTH));
        roundTrip(GameEventMsg.bonusSpawned(Bonus.CODE_CAMOUFLAGE));
        roundTrip(GameEventMsg.bonusPicked(4, Bonus.CODE_BOOSTER));
        roundTrip(GameEventMsg.bonusPicked(2, Bonus.CODE_SUPERCHARGER));
        // Fase 5: cuenta regresiva final (lleva el héroe líder / ladrón).
        roundTrip(GameEventMsg.countdownStarted(1));
        roundTrip(GameEventMsg.countdownCancelled(3));
        // Fase 6: muerte súbita (sin payload, estado global).
        roundTrip(GameEventMsg.suddenDeath());
        // F4 fase 5 (V6, doc 16 §6): los ocho eventos de las mecánicas
        // M1-M9, cada uno con su payload completo.
        roundTrip(GameEventMsg.noiseEmitted(2, 15, 8, 6, 1));
        roundTrip(GameEventMsg.noiseEmitted(0, 3, 4, 12, 5));
        roundTrip(GameEventMsg.surgeWarning(10));
        roundTrip(GameEventMsg.surgeFired());
        roundTrip(GameEventMsg.leaderMarked(2));
        roundTrip(GameEventMsg.leaderCleared());
        roundTrip(GameEventMsg.barrelExploded(9, 11));
        roundTrip(GameEventMsg.dashUsed(3));
        roundTrip(GameEventMsg.awardsComputed(List.of(
                new GameEventMsg.Award(1, 0),
                new GameEventMsg.Award(2, 3),
                new GameEventMsg.Award(3, 5))));
        roundTrip(GameEventMsg.awardsComputed(List.of()));
    }

    /**
     * F4 fase 5 (V6): {@code SetMatchOptions} — el mensaje nuevo del
     * apéndice ordinal 24 — sobrevive la ida y vuelta con una máscara de
     * 9 bits y un mutador distintivos.
     */
    @Test
    void setMatchOptionsIdaYVuelta() throws Exception {
        roundTrip(new SetMatchOptions(Features.DEFAULT, Mutator.NONE));
        roundTrip(new SetMatchOptions(Features.NONE, Mutator.TURBO));
        roundTrip(new SetMatchOptions(Features.fromMask(0b1_0101_0101), Mutator.PLOMO));
    }

    /**
     * F4 fase 8 (V8): {@code DashIntent} — el mensaje nuevo del apéndice
     * ordinal 25 — no lleva payload: el wire debe medir exactamente el
     * prefijo (4) + el byte de tipo (1), y la ida y vuelta devuelve un
     * {@code DashIntent} idéntico.
     */
    @Test
    void dashIntentIdaYVueltaSinPayload() throws Exception {
        Message decoded = roundTrip(new DashIntent());
        assertInstanceOf(DashIntent.class, decoded);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bos);
        MessageCodec.write(new DashIntent(), out);
        out.flush();
        byte[] wire = bos.toByteArray();
        assertEquals(5, wire.length,
                "DashIntent viaja sin payload: prefijo (4) + tipo (1)");
        assertEquals((byte) MessageType.DASH_INTENT.ordinal(), wire[4],
                "el byte de tipo es el ordinal 25 del apéndice V8");
    }

    @Test
    void matchEndIdaYVuelta() throws Exception {
        // F4 fase 5 (V6, S10): PlayerResult lleva seis enteros distintos
        // para cazar cualquier desorden del codec.
        roundTrip(new MatchEnd(MatchEnd.NO_WINNER,
                List.of(new MatchEnd.PlayerResult(1, 2, 10, 3, 7, 145))));
        roundTrip(new MatchEnd(0, List.of()));
    }

    @Test
    void pingPongIdaYVuelta() throws Exception {
        roundTrip(new Ping(1_700_000_000_123L));
        roundTrip(new Pong(-42L));
    }

    @Test
    void leaveIdaYVuelta() throws Exception {
        roundTrip(new Leave());
    }

    @Test
    void errorMsgIdaYVuelta() throws Exception {
        roundTrip(new ErrorMsg(ErrorCode.SALA_LLENA));
        roundTrip(new ErrorMsg(ErrorCode.VERSION_INCOMPATIBLE));
        roundTrip(new ErrorMsg(ErrorCode.SERVIDOR_CERRADO));
    }

    /** Todo código de ErrorCode sobrevive el codec (incluye los de F3 y SERVIDOR_CERRADO). */
    @Test
    void todosLosCodigosDeErrorIdaYVuelta() throws Exception {
        for (ErrorCode code : ErrorCode.values()) {
            roundTrip(new ErrorMsg(code));
        }
    }
}
