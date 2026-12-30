package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.net.ConnectionTarget;

/**
 * Tests de {@link ConnectForm} (fase 5, tareas 2.13–2.14): los tres
 * destinos del menú Online/LAN, edición de campos, validación y conversión
 * a configuración.
 */
class ConnectFormTest {

    private static LauncherConfig base() {
        return LauncherConfig.parse(new String[] {
            "--host", "vps.crystalheist.test", "--port", "5555",
            "--name", "Ana", "--key", "secreta",
        });
    }

    @Test
    void porDefectoUsaElServidorPublicoDeLasPropiedades() {
        ConnectForm form = new ConnectForm(base());
        assertEquals(ConnectionTarget.Mode.PUBLIC, form.mode());
        assertEquals("vps.crystalheist.test", form.effectiveHost());
        assertEquals(5555, form.effectivePort());
        assertEquals("secreta", form.effectiveKey());
        assertNull(form.validationError());
        ConnectionTarget target = form.target();
        assertEquals(ConnectionTarget.Mode.PUBLIC, target.mode());
        assertEquals("vps.crystalheist.test", target.host());
        assertEquals(5555, target.port());
    }

    @Test
    void ciclarModosPasaPorPublicoLocalYOtro() {
        ConnectForm form = new ConnectForm(base());
        form.cycleMode(1);
        assertEquals(ConnectionTarget.Mode.LOCAL, form.mode());
        assertEquals("localhost", form.effectiveHost());
        form.cycleMode(1);
        assertEquals(ConnectionTarget.Mode.OTHER, form.mode());
        assertEquals("vps.crystalheist.test", form.effectiveHost(), "arranca con el host base");
        form.cycleMode(1);
        assertEquals(ConnectionTarget.Mode.PUBLIC, form.mode(), "da la vuelta");
        form.cycleMode(-1);
        assertEquals(ConnectionTarget.Mode.OTHER, form.mode());
    }

    @Test
    void enModoOtroElHostEsEditableYSeValida() {
        ConnectForm form = new ConnectForm(base());
        form.cycleMode(1);
        form.cycleMode(1); // OTHER
        form.selectField(ConnectForm.Field.HOST);
        for (char c : "vps.crystalheist.test".toCharArray()) {
            form.backspace();
        }
        assertEquals("", form.hostInput());
        assertNotNull(form.validationError(), "sin host el formulario no es válido");
        for (char c : "192.168.1.20".toCharArray()) {
            form.typeChar(c);
        }
        assertEquals("192.168.1.20", form.hostInput());
        assertNull(form.validationError());
        ConnectionTarget target = form.target();
        assertEquals(ConnectionTarget.Mode.OTHER, target.mode());
        assertEquals("192.168.1.20", target.host());
        // caracteres no válidos en un host se ignoran
        form.typeChar(' ');
        form.typeChar('%');
        assertEquals("192.168.1.20", form.hostInput());
    }

    @Test
    void enModoPublicoLocalHostNoSeNavega() {
        ConnectForm form = new ConnectForm(base());
        assertFalse(form.visibleFields().contains(ConnectForm.Field.HOST));
        form.moveField(1); // PORT
        assertEquals(ConnectForm.Field.PORT, form.field());
        form.moveField(-1);
        assertEquals(ConnectForm.Field.TARGET, form.field());
        form.cycleMode(1);
        form.cycleMode(1); // OTHER
        assertTrue(form.visibleFields().contains(ConnectForm.Field.HOST));
    }

    @Test
    void elPuertoSoloAceptaDigitosYSeValidaElRango() {
        ConnectForm form = new ConnectForm(base());
        form.selectField(ConnectForm.Field.PORT);
        for (int i = 0; i < 3; i++) {
            form.backspace();
        }
        assertEquals("5", form.portInput());
        form.typeChar('a');
        form.typeChar('9');
        assertEquals("59", form.portInput(), "las letras no entran al puerto");
        assertNull(form.validationError());
        // 99999 (5 dígitos) está fuera de 1-65535
        ConnectForm fueraDeRango = new ConnectForm(
                LauncherConfig.parse(new String[] {"--port", "99999"}));
        assertNotNull(fueraDeRango.validationError(), "99999 está fuera de 1-65535");
        ConnectForm puertoCero = new ConnectForm(
                LauncherConfig.parse(new String[] {"--port", "0"}));
        assertNotNull(puertoCero.validationError(), "0 no es un puerto válido");
        // se limpia y se escribe el límite superior válido
        fueraDeRango.selectField(ConnectForm.Field.PORT);
        for (int i = 0; i < 5; i++) {
            fueraDeRango.backspace();
        }
        for (char c : "65535".toCharArray()) {
            fueraDeRango.typeChar(c);
        }
        assertNull(fueraDeRango.validationError());
        assertEquals(65535, fueraDeRango.effectivePort());
        fueraDeRango.typeChar('9');
        assertEquals("65535", fueraDeRango.portInput(), "máximo 5 dígitos");
    }

    @Test
    void laClaveEsEditableYSeConserva() {
        ConnectForm form = new ConnectForm(base());
        form.selectField(ConnectForm.Field.KEY);
        form.backspace();
        form.typeChar('X');
        assertEquals("secretX", form.keyInput());
        assertEquals("secretX", form.effectiveKey());
        form.typeChar(' ');
        assertEquals("secretX ", form.keyInput(), "la clave admite cualquier imprimible");
    }

    @Test
    void hostConEspaciosSeRechaza() {
        ConnectForm form = new ConnectForm(LauncherConfig.parse(new String[] {
            "--host", "host con espacio", "--port", "5555",
        }));
        assertNotNull(form.validationError());
    }

    @Test
    void convertirAConfiguracionMantieneNombreModoLag() {
        LauncherConfig base = LauncherConfig.parse(new String[] {
            "--host", "vps.crystalheist.test", "--port", "5555", "--name", "Ana",
            "--key", "secreta", "--lag", "200", "--mode", "menu",
        });
        ConnectForm form = new ConnectForm(base);
        form.cycleMode(1); // LOCAL
        form.selectField(ConnectForm.Field.PORT);
        for (int i = 0; i < 4; i++) {
            form.backspace();
        }
        for (char c : "5600".toCharArray()) {
            form.typeChar(c);
        }
        LauncherConfig resolved = form.toConfig(base);
        assertEquals("localhost", resolved.host());
        assertEquals(5600, resolved.port());
        assertEquals("Ana", resolved.name());
        assertEquals(200, resolved.lagMillis());
        assertEquals("secreta", resolved.key());
        // el formulario inválido no se puede convertir
        for (int i = 0; i < 4; i++) {
            form.backspace();
        }
        form.typeChar('0');
        assertNotNull(form.validationError());
        assertThrows(IllegalStateException.class, () -> form.toConfig(base));
        assertThrows(IllegalStateException.class, form::target);
    }

    @Test
    void navegacionRecorreTodosLosCamposVisibles() {
        ConnectForm form = new ConnectForm(base());
        form.cycleMode(1);
        form.cycleMode(1); // OTHER: TARGET, HOST, PORT, KEY, CONNECT
        form.selectField(ConnectForm.Field.TARGET);
        form.moveField(1);
        assertEquals(ConnectForm.Field.HOST, form.field());
        form.moveField(1);
        assertEquals(ConnectForm.Field.PORT, form.field());
        form.moveField(1);
        assertEquals(ConnectForm.Field.KEY, form.field());
        form.moveField(1);
        assertEquals(ConnectForm.Field.CONNECT, form.field());
        form.moveField(1);
        assertEquals(ConnectForm.Field.LAN_SCAN, form.field(), "tras conectar viene buscar LAN");
        form.moveField(1);
        assertEquals(ConnectForm.Field.TARGET, form.field(), "vuelve al inicio");
        form.moveField(-1);
        assertEquals(ConnectForm.Field.LAN_SCAN, form.field(), "hacia atrás da la vuelta");
        // al salir de OTHER con HOST seleccionado, el foco vuelve a TARGET
        form.selectField(ConnectForm.Field.HOST);
        form.cycleMode(1); // PUBLIC
        assertEquals(ConnectForm.Field.TARGET, form.field());
    }

    @Test
    void buscarLanEstaSiempreVisible() {
        // F4 fase 4: el botón de descubrimiento existe en los tres modos.
        for (ConnectionTarget.Mode m : ConnectionTarget.Mode.values()) {
            ConnectForm form = new ConnectForm(base());
            while (form.mode() != m) {
                form.cycleMode(1);
            }
            assertTrue(form.visibleFields().contains(ConnectForm.Field.LAN_SCAN),
                    "BUSCAR LAN debe estar en el modo " + m);
        }
    }

    @Test
    void aplicarUnaOfertaRellenaHostYPuertoEnModoOtro() {
        ConnectForm form = new ConnectForm(base());
        // partimos del servidor público, con clave escrita
        ServerOffer offer = new ServerOffer(loopback(), "Ana", 5555, 1, 3);
        form.applyOffer(offer);
        assertEquals(ConnectionTarget.Mode.OTHER, form.mode(), "la oferta fuerza el modo OTRO");
        assertEquals("127.0.0.1", form.hostInput());
        assertEquals(5555, form.effectivePort());
        assertNull(form.validationError(), "la oferta deja el formulario válido");
        assertEquals("secreta", form.effectiveKey(), "la clave se conserva");
        ConnectionTarget target = form.target();
        assertEquals(ConnectionTarget.Mode.OTHER, target.mode());
        assertEquals("127.0.0.1", target.host());
        assertEquals(5555, target.port());
    }

    @Test
    void aplicarUnaOfertaNulaLanza() {
        ConnectForm form = new ConnectForm(base());
        assertThrows(NullPointerException.class, () -> form.applyOffer(null));
    }

    @Test
    void laEtiquetaDeUnaOfertaMuestraNombreIpYJugadores() {
        ServerOffer offer = new ServerOffer(loopback(), "Ana", 5555, 1, 3);
        assertEquals("Ana  127.0.0.1:5555  (1/3)", ConnectForm.offerLabel(offer));
        assertEquals("", ConnectForm.offerLabel(null), "null da etiqueta vacía, no lanza");
    }

    private static java.net.InetAddress loopback() {
        try {
            return java.net.InetAddress.getByName("127.0.0.1");
        } catch (java.net.UnknownHostException e) {
            throw new AssertionError("loopback siempre resuelve", e);
        }
    }
}
