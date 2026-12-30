package ve.ucab.crystalheist.map;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * R7 — Sin callejones (plan 14 §6): caso que cumple ({@code vault01}) y
 * caso que la viola (una casilla de piso con un solo vecino libre fuera de
 * lo protegido).
 */
class NoDeadEndRuleTest {

    private final NoDeadEndRule rule = new NoDeadEndRule();

    @Test
    void vault01CumpleSinCallejones() throws Exception {
        assertTrue(rule.check(RuleTestMaps.vault01()).isEmpty(),
                "vault01 no tiene casillas de piso con un solo vecino libre");
    }

    @Test
    void unCallejonEnLaEsquinaInferiorViolaLaRegla() throws Exception {
        WorldMap map = RuleTestMaps.editedVault(g -> {
            // Cierra el único vecino vertical de (col 1, fila 17): queda con
            // un solo vecino libre (col 2, fila 17).
            g[16][1] = '#';
        });
        Violation v = rule.check(map).orElseThrow(
                () -> new AssertionError("el callejón en (1,17) debe violar R7"));
        assertTrue(v.detail().contains("(1,17)"),
                "la violación señala la casilla del callejón: " + v);
    }
}
