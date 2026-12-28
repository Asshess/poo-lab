package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Tests del formato del descubrimiento LAN (F4 fase 4, doc 13 §4.4): el
 * parseo defensivo de un {@code OFFER} (nunca lanza por un paquete raro) y la
 * construcción del mensaje. Caso que viola cada regla de validación (prefijo,
 * versión, campos numéricos) y el que la cumple. Sin sockets: todo puro.
 */
class ServerOfferTest {

    private static InetAddress loopback() {
        try {
            return InetAddress.getByName("127.0.0.1");
        } catch (UnknownHostException e) {
            throw new AssertionError("loopback siempre resuelve", e);
        }
    }

    @Test
    void unOfferValidoSeParseaCompleto() {
        Optional<ServerOffer> offer =
                ServerOffer.parse("CRYSTALHEIST|OFFER|1|Ana|5555|1|3", loopback());
        assertTrue(offer.isPresent(), "el OFFER del doc 13 §4.4 es válido");
        ServerOffer o = offer.get();
        assertEquals("Ana", o.hostName());
        assertEquals(5555, o.tcpPort());
        assertEquals(1, o.players());
        assertEquals(3, o.maxPlayers());
        assertEquals(loopback(), o.address(), "la IP sale del paquete, no del mensaje");
    }

    @Test
    void unPrefijoDistintoSeIgnora() {
        // Caso que viola: no empieza por CRYSTALHEIST.
        assertTrue(ServerOffer.parse("OTROJUEGO|OFFER|1|Ana|5555|1|3", loopback()).isEmpty());
        assertTrue(ServerOffer.parse("ana|OFFER|1|Ana|5555|1|3", loopback()).isEmpty(),
                "el prefijo casa exacto (mayúsculas)");
    }

    @Test
    void unMensajeQueNoEsOfferSeIgnora() {
        // Caso que viola: es un DISCOVER, no un OFFER.
        assertTrue(ServerOffer.parse("CRYSTALHEIST|DISCOVER|1", loopback()).isEmpty());
        assertTrue(ServerOffer.parse("CRYSTALHEIST|OTRO|1|Ana|5555|1|3", loopback()).isEmpty());
    }

    @Test
    void unaVersionDistintaSeIgnora() {
        // Caso que viola: versión 2 (no casa con la 1 del cliente).
        assertTrue(ServerOffer.parse("CRYSTALHEIST|OFFER|2|Ana|5555|1|3", loopback()).isEmpty());
        assertTrue(ServerOffer.parse("CRYSTALHEIST|OFFER|0|Ana|5555|1|3", loopback()).isEmpty());
    }

    @Test
    void unOfferConCamposFaltantesSeIgnora() {
        // Caso que viola: faltan campos (menos de 7).
        assertTrue(ServerOffer.parse("CRYSTALHEIST|OFFER|1|Ana|5555", loopback()).isEmpty());
        assertTrue(ServerOffer.parse("CRYSTALHEIST|OFFER|1|Ana", loopback()).isEmpty());
        assertTrue(ServerOffer.parse("", loopback()).isEmpty());
    }

    @Test
    void unPuertoNoNumericoSeIgnora() {
        // Caso que viola: el puerto TCP no es un entero.
        assertTrue(ServerOffer.parse("CRYSTALHEIST|OFFER|1|Ana|abc|1|3", loopback()).isEmpty());
        assertTrue(ServerOffer.parse("CRYSTALHEIST|OFFER|1|Ana||1|3", loopback()).isEmpty());
        assertTrue(ServerOffer.parse("CRYSTALHEIST|OFFER|1|Ana|55.5|1|3", loopback()).isEmpty());
    }

    @Test
    void unPuertoFueraDeRangoSeIgnora() {
        // Caso que viola: puerto fuera de 0..65535.
        assertTrue(ServerOffer.parse("CRYSTALHEIST|OFFER|1|Ana|70000|1|3", loopback()).isEmpty());
        assertTrue(ServerOffer.parse("CRYSTALHEIST|OFFER|1|Ana|-1|1|3", loopback()).isEmpty());
    }

    @Test
    void unNombreDeAnfitrionVacioSeIgnora() {
        // Caso que viola: el nombre del anfitrión viene vacío.
        assertTrue(ServerOffer.parse("CRYSTALHEIST|OFFER|1||5555|1|3", loopback()).isEmpty());
    }

    @Test
    void argumentosNulosDevuelvenVacio() {
        // Caso que viola: null no lanza (defensivo contra red rara).
        assertTrue(ServerOffer.parse(null, loopback()).isEmpty());
        assertTrue(ServerOffer.parse("CRYSTALHEIST|OFFER|1|Ana|5555|1|3", null).isEmpty());
    }

    @Test
    void construirYParsearEsIdaYVuelta() {
        // Caso que cumple: lo que construye el rescriptor lo parsea el cliente.
        String msg = ServerOffer.buildOffer("Ana", 5555, 2, 3);
        assertEquals("CRYSTALHEIST|OFFER|1|Ana|5555|2|3", msg);
        Optional<ServerOffer> offer = ServerOffer.parse(msg, loopback());
        assertTrue(offer.isPresent());
        assertEquals("Ana", offer.get().hostName());
        assertEquals(5555, offer.get().tcpPort());
        assertEquals(2, offer.get().players());
        assertEquals(3, offer.get().maxPlayers());
    }

    @Test
    void elMensajeDiscoverLlevaPrefijoYVersion() {
        assertEquals("CRYSTALHEIST|DISCOVER|1", LanDiscovery.discoverMessage());
        assertEquals(1, LanDiscovery.VERSION);
        assertEquals(5556, LanDiscovery.PORT, "el descubrimiento usa el UDP 5556 (doc 13 §4.4)");
    }
}