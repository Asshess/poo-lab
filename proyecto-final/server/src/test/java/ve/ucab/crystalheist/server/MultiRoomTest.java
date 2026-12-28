package ve.ucab.crystalheist.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.map.RuleBasedMapGenerator;
import ve.ucab.crystalheist.net.RoomVisibility;

/**
 * Tests unitarios del modo multi-sala del {@link RoomManager} (F3 fase 7,
 * doc 15): códigos, normalización, arbitraje del último puesto por el hilo
 * de la sala y elección de la sala pública más antigua en la partida
 * rápida. La selección de sala con errores de red ({@code SALA_NO_EXISTE},
 * {@code SERVIDOR_LLENO}, …) se prueba con clientes reales en
 * {@link MultiRoomIntegrationTest}.
 *
 * <p>El reloj es {@link FakeClock} congelado: los temporizadores de la sala
 * (cuenta regresiva, cierre por vacía) no disparan solos, así que el hilo
 * de la sala solo procesa su inbox. Donde importa el orden de los comandos
 * se usa {@link Room#runOnce()} a mano, sin hilo (patrón ya usado en la
 * fase 2).</p>
 */
class MultiRoomTest {

    private static final String CLAVE = "clave123";

    /** Config multi-sala: 4 salas, cooldown de creación 5 s. */
    private static ServerConfig configMulti(int maxRooms) {
        return new ServerConfig(0, CLAVE, 16, 16, 60,
                5_000, 10_000, 10_000, 64, 900, 3_000, maxRooms, 5_000, 600_000, false);
    }

    private static RoomManager managerCon(FakeClock clock, int maxRooms) {
        return new RoomManager(configMulti(maxRooms), clock, "IGNORADO",
                RuleBasedMapGenerator.standard(), new Random(7L));
    }

    // ------------------------------------------------------------------
    // Códigos y normalización (doc 15 §4)
    // ------------------------------------------------------------------

    @Test
    void newCodeNuncaRepiteUnCodigoOcupado() {
        Set<String> inUse = new TreeSet<>();
        Random random = new Random(42L);
        for (int i = 0; i < 500; i++) {
            inUse.add(RoomManager.generateRoomCode(random));
        }
        for (int i = 0; i < 500; i++) {
            String code = RoomManager.newCode(inUse, random);
            assertEquals(4, code.length(), "el código tiene 4 letras: " + code);
            assertFalse(inUse.contains(code),
                    "newCode devolvió un código ya en uso: " + code);
            for (char c : code.toCharArray()) {
                assertTrue(RoomManager.CODE_ALPHABET.indexOf(c) >= 0,
                        "código fuera del alfabeto: " + code);
            }
        }
    }

    @Test
    void normalizeCodeMayusculizaYQuitaEspacios() {
        assertEquals("KQTR", RoomManager.normalizeCode(" kqtr "));
        assertEquals("KQTR", RoomManager.normalizeCode("KqTr"));
        assertEquals("ABCD", RoomManager.normalizeCode("a b\tc d"));
        assertEquals("", RoomManager.normalizeCode(null), "null normaliza a vacío");
        assertEquals("", RoomManager.normalizeCode("   "));
        // Caso que cumple: un código imposible simplemente no existe
        // (no se valida el alfabeto aquí; el manager responde SALA_NO_EXISTE).
        assertEquals("ZZZZ", RoomManager.normalizeCode("zzzz"));
    }

    // ------------------------------------------------------------------
    // Arbitraje del último puesto (doc 15 §9: «solo uno entra»)
    // ------------------------------------------------------------------

    @Test
    void cuatroJoinsALaSolaSoloTresSeSientanYElCuartoEspera() {
        FakeClock clock = new FakeClock();
        RoomManager manager = managerCon(clock, 4);
        // Sala suelta (sin hilo arrancado): los comandos se procesan a mano
        // con runOnce(), en el orden exacto en que llegan.
        Room sala = new Room("ABCD", configMulti(4), clock, manager,
                RuleBasedMapGenerator.standard(), new Random(1L), RoomVisibility.PUBLIC);
        sala.submit(new RoomCommand.Join(1, "Ana"));
        sala.submit(new RoomCommand.Join(2, "Bob"));
        sala.submit(new RoomCommand.Join(3, "Cal"));
        sala.submit(new RoomCommand.Join(4, "Dan"));

        sala.runOnce(); // drena los cuatro de una vez

        assertEquals(3, sala.seatedCount(),
                "el hilo de la sala sienta como máximo SLOTS (3) jugadores");
        assertTrue(sala.stillHas(1) && sala.stillHas(2) && sala.stillHas(3),
                "los tres primeros quedan sentados");
        assertTrue(sala.stillHas(4),
                "el cuarto no se sienta pero queda presente (espera de puesto)");

        // Promoción: sale el primero y el que esperaba entra (F2 intacto).
        sala.submit(new RoomCommand.LeaveMsg(1));
        sala.runOnce();
        assertEquals(3, sala.seatedCount(), "la plaza libre la ocupa el que esperaba");
        assertFalse(sala.stillHas(1), "el que salió ya no está presente");
        assertTrue(sala.stillHas(4), "el waiter fue promovido a puesto");
    }

    // ------------------------------------------------------------------
    // Partida rápida: la sala pública abierta más antigua (doc 15 §3)
    // ------------------------------------------------------------------

    @Test
    void quickPlayEligeLaSalaPublicaMasAntiguaConPuestoLibre() throws Exception {
        FakeClock clock = new FakeClock();
        RoomManager manager = managerCon(clock, 4);

        // t=0: Ana rápido → no hay candidatas → crea la sala A (pública).
        manager.quickPlay(1);
        Room salaA = uniqueRoom(manager);
        esperarHasta(() -> salaA.seatedCount() == 1, 2000);

        // t=100: Bob crea la sala B (pública, más nueva).
        clock.advance(100);
        manager.createRoom(2, RoomVisibility.PUBLIC);
        Room salaB = otherRoom(manager, salaA);
        esperarHasta(() -> salaB.seatedCount() == 1, 2000);

        // t=200: Cal rápido → A es más antigua y tiene puesto libre → entra A.
        clock.advance(100);
        manager.quickPlay(3);
        esperarHasta(() -> salaA.seatedCount() == 2, 2000);
        assertTrue(salaA.stillHas(3), "la rápida eligió la sala más antigua (A)");
        assertFalse(salaB.stillHas(3), "no entró en la sala más nueva (B)");

        // Dan rápido → A sigue siendo la más antigua con puesto → entra A.
        manager.quickPlay(4);
        esperarHasta(() -> salaA.seatedCount() == 3, 2000);
        assertEquals(3, salaA.seatedCount(), "A queda llena (3 puestos)");

        // Con A llena, la siguiente rápida va a B (la única con puesto).
        manager.quickPlay(5);
        esperarHasta(() -> salaB.seatedCount() == 2, 2000);
        assertTrue(salaB.stillHas(5), "con A llena, la rápida entró en B");
        manager.quickPlay(6);
        esperarHasta(() -> salaB.seatedCount() == 3, 2000);

        // Ya no hay candidatas (A y B llenas) → la rápida crea la C.
        manager.quickPlay(7);
        Room salaC = thirdRoom(manager, salaA, salaB);
        esperarHasta(() -> salaC.seatedCount() == 1, 2000);
        assertTrue(salaC.stillHas(7), "sin candidatas, la rápida creó una sala nueva (C)");
    }

    @Test
    void quickPlayEnModoSalaUnicaReintentaLaEntrada() {
        // Sala única (maxRooms = 1): quickPlay no crea salas; reintenta la
        // entrada en la sala pre-creada (doc 15 §5). No debe explotar ni
        // crear nada.
        FakeClock clock = new FakeClock();
        ServerConfig lan = ServerConfig.lanConfig(0, CLAVE);
        RoomManager manager = new RoomManager(lan, clock, "LANE",
                RuleBasedMapGenerator.standard(), new Random(3L));
        assertTrue(manager.isSingleRoom());
        manager.quickPlay(1); // sala pre-creada: entra (o reintenta)
        manager.quickPlay(1); // idempotente: el guard de la sala lo ignora
        assertEquals(1, manager.roomCount());
        assertEquals("LANE", manager.roomCode());
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    private static Room uniqueRoom(RoomManager manager) {
        assertEquals(1, manager.roomCount(), "debe haber exactamente una sala");
        for (String code : manager.roomCodes()) {
            return manager.roomByCode(code);
        }
        throw new AssertionError("sin salas");
    }

    private static Room otherRoom(RoomManager manager, Room exclude) {
        assertEquals(2, manager.roomCount());
        for (String code : manager.roomCodes()) {
            Room room = manager.roomByCode(code);
            if (room != exclude) {
                return room;
            }
        }
        throw new AssertionError("sin la segunda sala");
    }

    private static Room thirdRoom(RoomManager manager, Room a, Room b) {
        assertEquals(3, manager.roomCount());
        for (String code : manager.roomCodes()) {
            Room room = manager.roomByCode(code);
            if (room != a && room != b) {
                return room;
            }
        }
        throw new AssertionError("sin la tercera sala");
    }

    private static void esperarHasta(java.util.function.BooleanSupplier condition, long timeoutMillis)
            throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMillis;
        while (!condition.getAsBoolean() && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
        assertTrue(condition.getAsBoolean(), "la condición no se cumplió en " + timeoutMillis + " ms");
    }
}