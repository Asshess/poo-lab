package ve.ucab.crystalheist.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * Tests de {@link ServerConfig}: los valores estándar del enunciado y la
 * validación de cada parámetro.
 */
class ServerConfigTest {

    @Test
    void configPorDefectoUsaLosValoresDelEnunciado() {
        ServerConfig config = ServerConfig.defaultConfig(5555, "clave");

        assertEquals(5555, config.port());
        assertEquals("clave", config.password());
        assertEquals(16, config.maxTotalConnections());
        assertEquals(6, config.maxConnectionsPerIp());
        assertEquals(60, config.maxMessagesPerSecond());
        assertEquals(5_000, config.helloTimeoutMillis());
        assertEquals(10_000, config.idleTimeoutMillis());
        assertEquals(10_000, config.emptyRoomCloseMillis());
        assertEquals(64, config.snapshotOutboxCapacity());
        assertEquals(900, config.dormantTicks());
        assertEquals(3_000, config.countdownMillis());
    }

    @Test
    void elPuertoCeroSePermiteParaPuertoEfimero() {
        ServerConfig config = new ServerConfig(0, "", 16, 6, 60, 5_000, 10_000, 10_000, 64, 900, 3_000);

        assertEquals(0, config.port());
    }

    @Test
    void puertoFueraDeRangoSeRechaza() {
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(-1, "", 16, 6, 60, 5_000, 10_000, 10_000, 64, 900, 3_000));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(65536, "", 16, 6, 60, 5_000, 10_000, 10_000, 64, 900, 3_000));
    }

    @Test
    void claveNullSeRechaza() {
        assertThrows(NullPointerException.class,
                () -> new ServerConfig(5555, null, 16, 6, 60, 5_000, 10_000, 10_000, 64, 900, 3_000));
    }

    @Test
    void topesYTimeoutsNoPositivosSeRechazan() {
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 0, 6, 60, 5_000, 10_000, 10_000, 64, 900, 3_000));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 0, 60, 5_000, 10_000, 10_000, 64, 900, 3_000));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 0, 5_000, 10_000, 10_000, 64, 900, 3_000));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 0, 10_000, 10_000, 64, 900, 3_000));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 5_000, 0, 10_000, 64, 900, 3_000));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 5_000, 10_000, 0, 64, 900, 3_000));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 5_000, 10_000, 10_000, 0, 900, 3_000));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 5_000, 10_000, 10_000, 64, 0, 3_000));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 5_000, 10_000, 10_000, 64, 900, 0));
    }
}
