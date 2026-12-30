package ve.ucab.crystalheist.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.Random;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.map.FixedMapGenerator;

/**
 * Tests del {@link GameServer} sobre la fuente de aleatoriedad (F5, regla 4 de
 * {@code AGENTS.md}): el código de sala y las semillas de partida salen del
 * {@code Random} inyectado, así que dos servidores con la MISMA semilla deben
 * generar el MISMO código de sala (partida reproducible con {@code --seed}).
 *
 * <p>El constructor de 2 argumentos siembra con {@code System.nanoTime()}: no
 * es determinista a propósito (producción), así que estos tests usan el
 * constructor de 4 argumentos con semilla fija, igual que {@code ServerMain}
 * con {@code --seed}. El código de sala solo existe en modo sala única
 * ({@code maxRooms == 1}), así que la config usa 1 sala.</p>
 */
class GameServerTest {

    private static final String CLAVE = "clave123";

    /** Config de sala única: el código de sala lo genera el RoomManager. */
    private static ServerConfig configSalaUnica() {
        return new ServerConfig(0, CLAVE, 16, 16, 60,
                5_000, 10_000, 10_000, 64, 900, 3_000, 1, 5_000, 600_000, false);
    }

    /**
     * Caso que CUMPLE la regla: la misma semilla produce el mismo código de
     * sala en dos instancias distintas del servidor.
     */
    @Test
    void laMismaSemillaProduceElMismoCodigoDeSala() {
        GameServer a = new GameServer(configSalaUnica(), new FakeClock(),
                new FixedMapGenerator(), new Random(2026L));
        GameServer b = new GameServer(configSalaUnica(), new FakeClock(),
                new FixedMapGenerator(), new Random(2026L));
        assertEquals(a.roomCode(), b.roomCode(),
                "dos servidores con la misma semilla deben generar el mismo código");
    }

    /**
     * Caso que acota el bug que se corrigió en F5: el código SÍ depende de la
     * semilla inyectada (si el servidor usara {@code new Random()} suelto o una
     * fuente fija, semillas distintas darían el mismo código y esto fallaría).
     */
    @Test
    void semillasDistintasProducenCodigosDistintos() {
        GameServer a = new GameServer(configSalaUnica(), new FakeClock(),
                new FixedMapGenerator(), new Random(1L));
        GameServer b = new GameServer(configSalaUnica(), new FakeClock(),
                new FixedMapGenerator(), new Random(2L));
        assertNotEquals(a.roomCode(), b.roomCode(),
                "semillas distintas deben dar códigos distintos (el código sale de la semilla)");
    }
}