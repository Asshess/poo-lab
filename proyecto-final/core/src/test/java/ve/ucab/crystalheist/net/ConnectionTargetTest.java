package ve.ucab.crystalheist.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests de {@link ConnectionTarget} (fase 5): los tres modos del menú
 * Online/LAN y la validación de host y puerto.
 */
class ConnectionTargetTest {

    @Test
    void servidorPublicoGuardaModoHostYPuerto() {
        ConnectionTarget target = ConnectionTarget.publicServer("vps.ejemplo", 5555);
        assertEquals(ConnectionTarget.Mode.PUBLIC, target.mode());
        assertEquals("vps.ejemplo", target.host());
        assertEquals(5555, target.port());
        assertFalse(target.isLocal());
    }

    @Test
    void localUsaLocalhostYMarcaElModoLocal() {
        ConnectionTarget target = ConnectionTarget.local(5555);
        assertEquals(ConnectionTarget.Mode.LOCAL, target.mode());
        assertEquals(ConnectionTarget.LOCAL_HOST, target.host());
        assertEquals("localhost", target.host());
        assertEquals(5555, target.port());
        assertTrue(target.isLocal());
    }

    @Test
    void otroGuardaLaIpEscritaAMano() {
        ConnectionTarget target = ConnectionTarget.other("192.168.1.20", 5600);
        assertEquals(ConnectionTarget.Mode.OTHER, target.mode());
        assertEquals("192.168.1.20", target.host());
        assertEquals(5600, target.port());
        assertFalse(target.isLocal());
    }

    @Test
    void elHostSeRecorta() {
        ConnectionTarget target = ConnectionTarget.other("  10.0.0.7  ", 5555);
        assertEquals("10.0.0.7", target.host());
    }

    @Test
    void puertoFueraDeRangoSeRechaza() {
        assertThrows(IllegalArgumentException.class,
                () -> ConnectionTarget.local(0));
        assertThrows(IllegalArgumentException.class,
                () -> ConnectionTarget.local(65536));
        assertThrows(IllegalArgumentException.class,
                () -> ConnectionTarget.other("10.0.0.7", -5));
    }

    @Test
    void hostVacioONuloSeRechaza() {
        assertThrows(IllegalArgumentException.class,
                () -> ConnectionTarget.other("", 5555));
        assertThrows(IllegalArgumentException.class,
                () -> ConnectionTarget.other("   ", 5555));
        assertThrows(IllegalArgumentException.class,
                () -> ConnectionTarget.other(null, 5555));
    }

    @Test
    void modeNuloSeRechaza() {
        assertThrows(NullPointerException.class,
                () -> new ConnectionTarget(null, "localhost", 5555));
    }
}
