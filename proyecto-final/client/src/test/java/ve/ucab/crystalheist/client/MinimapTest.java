package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests del minimapa (F4 fase 3, A2): la regla «los rivales solo aparecen
 * si brillan» ({@code 07} A2) y el escalado mundo→cuadro. Caso que la viola
 * un rival sin brillo que aparece (o uno con brillo que se oculta); el que
 * la cumple: las cuatro combinaciones carried×camuflado. El escalado se
 * comprueba en las esquinas (el mundo entero cabe en el cuadro) y en la
 * orientación norte-arriba.
 */
class MinimapTest {

    @Test
    void unRivalApareceSoloSiBrilla() {
        // brilla: lleva cristales y no está camuflado → aparece
        assertTrue(Minimap.showsRival(1, false), "un rival con 1 cristal y sin camuflaje brilla");
        assertTrue(Minimap.showsRival(5, false), "un rival con 5 cristales brilla");
        // sin brillo: sin cristales, o camuflado (aunque lleve) → se oculta
        assertFalse(Minimap.showsRival(0, false), "un rival sin cristales no brilla");
        assertFalse(Minimap.showsRival(0, true), "un rival camuflado sin cristales no brilla");
        assertFalse(Minimap.showsRival(3, true), "el camuflaje apaga el brillo (RF-20): no aparece");
    }

    @Test
    void elAnchoMapeaElMundoCompletoALasEsquinas() {
        int cols = 31;
        assertEquals(0f, Minimap.px(0f, cols), 1e-4f, "la columna 0 queda en el borde izquierdo");
        assertEquals(Minimap.WIDTH_PX, Minimap.px(cols, cols), 1e-3f,
                "la última columna cae en el borde derecho del cuadro");
        assertEquals(Minimap.WIDTH_PX / 2f, Minimap.px(cols / 2f, cols), 1e-3f,
                "la mitad del mapa cae en la mitad del cuadro");
    }

    @Test
    void elNorteQuedaArribaIgualQueEnElMundo() {
        int rows = 19;
        float boxH = Minimap.height(31, rows);
        // fila 0 = sur → abajo del cuadro (offset Y = boxH), como el mundo
        assertEquals(boxH, Minimap.py(0f, rows, boxH), 1e-3f,
                "la fila 0 (sur) queda abajo del cuadro");
        // fila mayor = norte → arriba del cuadro (offset Y = 0)
        assertEquals(0f, Minimap.py(rows, rows, boxH), 1e-3f,
                "la última fila (norte) queda arriba del cuadro");
    }

    @Test
    void elAltoMantieneLaProporcionDelMapa() {
        // 31×19 → alto = 150 * 19/31 ≈ 91.9
        float h = Minimap.height(31, 19);
        assertEquals(Minimap.WIDTH_PX * 19f / 31f, h, 1e-3f,
                "el alto respeta la proporción rows/cols del mapa");
        assertTrue(h > 0 && h < Minimap.WIDTH_PX, "un mapa ancho (31×19) da un cuadro apaisado");
    }

    @Test
    void elCuadroViveEnLaEsquinaInferiorDerechaConMargen() {
        int screenW = 768;
        float left = Minimap.left(screenW);
        float bottom = Minimap.bottom();
        float boxH = Minimap.height(31, 19);
        // el cuadro termina a MARGIN_PX del borde derecho y del inferior (Y-up)
        assertEquals(screenW - Minimap.MARGIN_PX, left + Minimap.WIDTH_PX, 1e-3f,
                "el borde derecho del cuadro deja el margen");
        assertEquals(Minimap.MARGIN_PX, bottom, 1e-3f,
                "el borde inferior del cuadro queda a MARGIN_PX de la base (Y-up)");
        assertTrue(left > 0 && bottom > 0, "el cuadro cabe en la pantalla");
        assertTrue(bottom + boxH < 448, "el cuadro no llega al HUD (va por abajo)");
    }
}