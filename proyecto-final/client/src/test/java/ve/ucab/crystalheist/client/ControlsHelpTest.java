package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests de la pantalla de controles (F4 fase 4, {@code 07} §6): la lista no se
 * queda vacía, cada línea tiene tecla y acción, y las teclas casa con las
 * reales de {@code GameView.readInput} (WASD/flechas, J, K, ESC).
 */
class ControlsHelpTest {

    @Test
    void laListaDeControlesNoEstaVaciaYCadaLineaTieneSentido() {
        List<ControlsHelp.Control> controls = ControlsHelp.controls();
        assertFalse(controls.isEmpty(), "debe haber al menos un control");
        for (ControlsHelp.Control c : controls) {
            assertFalse(c.keys() == null || c.keys().isBlank(), "toda línea tiene teclas");
            assertFalse(c.action() == null || c.action().isBlank(), "toda línea tiene acción");
        }
    }

    @Test
    void lasTeclasSonLasRealesDelJuego() {
        // Casa con GameView.readInput: mover (WASD/flechas), J disparar,
        // K habilidad, ESC pausa/menú (doc 07 §6).
        String all = ControlsHelp.controls().stream()
                .map(ControlsHelp.Control::keys)
                .reduce("", (a, b) -> a + " " + b);
        assertTrue(all.contains("WASD"), "debe listar WASD");
        assertTrue(all.contains("J"), "debe listar J (disparar)");
        assertTrue(all.contains("K"), "debe listar K (habilidad)");
        assertTrue(all.contains("ESC"), "debe listar ESC (pausa/menú)");
        // M9 (doc 16 §M9): la esquiva es tecla fija documentada — la lista
        // debe incluirla (la envía OnlineView con Shift).
        assertTrue(all.contains("SHIFT"), "debe listar SHIFT (esquiva, M9)");
    }

    @Test
    void laVersionCompactaMencionaLasCuatroAcciones() {
        String one = ControlsHelp.oneLiner();
        assertTrue(one.contains("mover"));
        assertTrue(one.contains("disparar"));
        assertTrue(one.contains("habilidad"));
        assertTrue(one.contains("menú") || one.contains("menu"));
        // M9: la versión compacta también menciona la esquiva.
        assertTrue(one.contains("esquiva"), "la compacta debe mencionar la esquiva");
    }

    @Test
    void laListaEsInmutable() {
        List<ControlsHelp.Control> controls = ControlsHelp.controls();
        assertThrows(UnsupportedOperationException.class,
                () -> controls.add(new ControlsHelp.Control("X", "y")));
    }
}