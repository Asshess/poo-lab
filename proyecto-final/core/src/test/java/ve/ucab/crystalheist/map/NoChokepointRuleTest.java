package ve.ucab.crystalheist.map;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * R5 — Sin cuello de botella único (plan 14 §6): caso que cumple
 * ({@code vault01}) y caso que la viola (un único paso entre el spawn de P1
 * y el Núcleo, fuera de las celdas protegidas).
 */
class NoChokepointRuleTest {

    private final NoChokepointRule rule = new NoChokepointRule();

    @Test
    void vault01CumpleSinCuellosDeBotella() throws Exception {
        assertTrue(rule.check(RuleTestMaps.vault01()).isEmpty(),
                "ninguna casilla de las rutas de vault01 deja encerrado a un jugador");
    }

    @Test
    void unUnicoPasoEnLaRutaViolaLaRegla() throws Exception {
        char[][] arena = RuleTestMaps.emptyArena();
        // Muro completo en la fila 4 salvo la columna 15: único paso al Núcleo
        // para P1, y (15,4) no cae en zona protegida.
        for (int c = 1; c <= 29; c++) {
            if (c != 15) {
                arena[4][c] = '#';
            }
        }
        WorldMap map = RuleTestMaps.fromGrid(arena);
        Violation v = rule.check(map).orElseThrow(
                () -> new AssertionError("el paso único en fila 4 debe violar R5"));
        assertTrue(v.detail().contains("cuello de botella"),
                "la violación explica el cuello de botella: " + v);
    }
}
