package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.BindException;
import org.junit.jupiter.api.Test;

/**
 * Tests de la lógica pura del menú Solo/Online ({@link MainView}).
 */
class MainViewTest {

    /**
     * Regresión (en vivo, F2 fase 3): al elegir SOLO con J o ENTER, el
     * menú no debe abrir GameView mientras la tecla siga pulsada; si no,
     * GameView (que confirma la clase con isKeyPressed) confirma con la
     * primera clase y salta la pantalla de selección.
     */
    @Test
    void noAbreLaVistaMientrasLaTeclaDeConfirmacionSiguePulsada() {
        assertTrue(MainView.debeEsperarConfirmacion(true, true),
                "con el modo pedido y J/ENTER aún pulsado, se espera un frame más");
        assertFalse(MainView.debeEsperarConfirmacion(true, false),
                "al soltar la tecla se abre la vista elegida");
        assertFalse(MainView.debeEsperarConfirmacion(false, true),
                "sin modo pendiente no hay nada que esperar");
    }

    /**
     * Doc 13 §4.2 regla 4: si el puerto está ocupado al alojar, el menú
     * muestra "Puerto en uso" y no el texto técnico del BindException.
     */
    @Test
    void elPuertoOcupadoSeTraduceAMensajeClaro() {
        String mensaje = MainView.describeHostError(
                new BindException("Address already in use"));
        assertTrue(mensaje.contains("Puerto en uso"), mensaje);
        String otro = MainView.describeHostError(new IOException("permiso denegado"));
        assertTrue(otro.startsWith("No se pudo alojar"), otro);
    }
}
