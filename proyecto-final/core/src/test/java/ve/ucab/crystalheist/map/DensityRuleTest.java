package ve.ucab.crystalheist.map;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * R6 — Densidad (plan 14 §6): entre 55 % y 85 % del mapa es piso. Caso que
 * cumple ({@code vault01}, 66,9 %) y caso que la viola (todo piso, 100 %).
 */
class DensityRuleTest {

    private final DensityRule rule = new DensityRule();

    @Test
    void vault01CumpleLaDensidad() throws Exception {
        assertTrue(rule.check(RuleTestMaps.vault01()).isEmpty(),
                "vault01 tiene 66,9 % de piso, dentro de [0.55, 0.85]");
    }

    @Test
    void unMapaDemasiadoAbiertoViolaLaDensidad() throws Exception {
        char[][] arena = RuleTestMaps.emptyArena();
        // Sin muros interiores ni borde: todo el mapa es piso (ratio 1.0).
        for (int r = 0; r < arena.length; r++) {
            for (int c = 0; c < arena[0].length; c++) {
                if (arena[r][c] == '#') {
                    arena[r][c] = '.';
                }
            }
        }
        WorldMap map = RuleTestMaps.fromGrid(arena);
        Violation v = rule.check(map).orElseThrow(
                () -> new AssertionError("un mapa 100 % piso debe violar R6"));
        assertTrue(v.detail().contains("densidad"), "el detalle indica la densidad: " + v);
    }
}
