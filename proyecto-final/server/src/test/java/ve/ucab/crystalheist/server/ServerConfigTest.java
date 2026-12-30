package ve.ucab.crystalheist.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests de {@link ServerConfig}: los valores estándar del enunciado, la
 * validación de cada parámetro y las fábricas de sala única / multi-sala
 * (F3 fase 7).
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
        // F3 fase 7 (doc 15 §3 y §7): 4 salas simultáneas y una creación
        // de sala cada 5 s por conexión.
        assertEquals(4, config.maxRooms());
        assertEquals(5_000, config.roomCreateCooldownMillis());
    }

    @Test
    void lanConfigEsIgualPeroConSalaUnica() {
        ServerConfig lan = ServerConfig.lanConfig(5555, "clave");

        assertEquals(1, lan.maxRooms(), "el servidor LAN/embebido tiene una sola sala");
        assertEquals(5_000, lan.roomCreateCooldownMillis());
        // El resto de los valores debe ser idéntico al de defaultConfig.
        ServerConfig std = ServerConfig.defaultConfig(5555, "clave");
        assertEquals(std.maxTotalConnections(), lan.maxTotalConnections());
        assertEquals(std.maxConnectionsPerIp(), lan.maxConnectionsPerIp());
        assertEquals(std.maxMessagesPerSecond(), lan.maxMessagesPerSecond());
        assertEquals(std.helloTimeoutMillis(), lan.helloTimeoutMillis());
        assertEquals(std.idleTimeoutMillis(), lan.idleTimeoutMillis());
        assertEquals(std.emptyRoomCloseMillis(), lan.emptyRoomCloseMillis());
        assertEquals(std.snapshotOutboxCapacity(), lan.snapshotOutboxCapacity());
        assertEquals(std.dormantTicks(), lan.dormantTicks());
        assertEquals(std.countdownMillis(), lan.countdownMillis());
    }

    @Test
    void elPuertoCeroSePermiteParaPuertoEfimero() {
        ServerConfig config = new ServerConfig(0, "", 16, 6, 60, 5_000, 10_000, 10_000, 64, 900, 3_000, 4, 5_000, 600_000, false);

        assertEquals(0, config.port());
    }

    @Test
    void puertoFueraDeRangoSeRechaza() {
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(-1, "", 16, 6, 60, 5_000, 10_000, 10_000, 64, 900, 3_000, 4, 5_000, 600_000, false));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(65536, "", 16, 6, 60, 5_000, 10_000, 10_000, 64, 900, 3_000, 4, 5_000, 600_000, false));
    }

    @Test
    void claveNullSeRechaza() {
        assertThrows(NullPointerException.class,
                () -> new ServerConfig(5555, null, 16, 6, 60, 5_000, 10_000, 10_000, 64, 900, 3_000, 4, 5_000, 600_000, false));
    }

    @Test
    void topesYTimeoutsNoPositivosSeRechazan() {
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 0, 6, 60, 5_000, 10_000, 10_000, 64, 900, 3_000, 4, 5_000, 600_000, false));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 0, 60, 5_000, 10_000, 10_000, 64, 900, 3_000, 4, 5_000, 600_000, false));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 0, 5_000, 10_000, 10_000, 64, 900, 3_000, 4, 5_000, 600_000, false));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 0, 10_000, 10_000, 64, 900, 3_000, 4, 5_000, 600_000, false));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 5_000, 0, 10_000, 64, 900, 3_000, 4, 5_000, 600_000, false));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 5_000, 10_000, 0, 64, 900, 3_000, 4, 5_000, 600_000, false));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 5_000, 10_000, 10_000, 0, 900, 3_000, 4, 5_000, 600_000, false));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 5_000, 10_000, 10_000, 64, 0, 3_000, 4, 5_000, 600_000, false));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 5_000, 10_000, 10_000, 64, 900, 0, 4, 5_000, 600_000, false));
    }

    @Test
    void maxRoomsYCooldownNoPositivosSeRechazan() {
        // F3 fase 7: maxRooms >= 1 (cero salas no es un servidor) y el
        // cooldown de creación estrictamente positivo.
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 5_000, 10_000, 10_000, 64, 900, 3_000, 0, 5_000, 600_000, false));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 5_000, 10_000, 10_000, 64, 900, 3_000, -3, 5_000, 600_000, false));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 5_000, 10_000, 10_000, 64, 900, 3_000, 4, 0, 600_000, false));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 5_000, 10_000, 10_000, 64, 900, 3_000, 4, -1, 600_000, false));
    }

    @Test
    void inactiveRoomCloseNoPositivoSeRechaza() {
        // F4 fase 4: el plazo de cierre por inactividad (doc 15 §3) debe ser
        // estrictamente positivo, como el resto de plazos de ServerConfig.
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 5_000, 10_000, 10_000, 64, 900, 3_000, 4, 5_000, 0, false));
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig(5555, "", 16, 6, 60, 5_000, 10_000, 10_000, 64, 900, 3_000, 4, 5_000, -60_000, false));
    }

    @Test
    void elPlazoDeInactividadPorDefectoEsDiezMinutos() {
        // doc 15 §3: sala OPEN sin actividad se cierra a los 10 min.
        assertEquals(600_000, ServerConfig.defaultConfig(5555, "").inactiveRoomCloseMillis());
        assertEquals(600_000, ServerConfig.lanConfig(0, "").inactiveRoomCloseMillis());
    }

    @Test
    void salaUnicaEsElCasoBordeDeMaxRooms() {
        // Caso que cumple: maxRooms = 1 es válido (servidor LAN).
        assertTrue(ServerConfig.lanConfig(0, "").maxRooms() == 1);
    }

    /**
     * F4 fase 5 (doc 16 §2): el modo desarrollo arranca apagado (sin
     * {@code --dev} el lobby no ofrece el panel de interruptores) y
     * {@code withDevMode} lo enciende sin tocar el resto de la
     * configuración.
     */
    @Test
    void devModeArrancaApagadoYWithDevModeLoEnciendeSinTocarNadaMas() {
        ServerConfig base = ServerConfig.defaultConfig(5555, "clave");
        assertFalse(base.devMode(), "sin --dev el servidor no está en modo desarrollo");
        ServerConfig dev = base.withDevMode(true);
        assertTrue(dev.devMode(), "withDevMode(true) debe encender el modo desarrollo");
        // El resto de la configuración se conserva (copia, no mutación).
        assertEquals(base.port(), dev.port());
        assertEquals(base.password(), dev.password());
        assertEquals(base.maxRooms(), dev.maxRooms());
        assertEquals(base.inactiveRoomCloseMillis(), dev.inactiveRoomCloseMillis());
        assertFalse(base.devMode(), "la copia no debe mutar la configuración original");
        // lanConfig hereda el devMode de la base (un LAN --dev también
        // muestra el panel).
        assertTrue(ServerConfig.lanConfig(0, "clave").withDevMode(true).devMode());
    }
}