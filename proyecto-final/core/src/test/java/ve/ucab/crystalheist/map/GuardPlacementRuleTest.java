package ve.ucab.crystalheist.map;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * R8 — Guardias bien ubicados (plan 14 §6): caso que cumple
 * ({@code vault01}) y casos que la violan (guardia cerca de un spawn y
 * guardia cerca del Núcleo).
 */
class GuardPlacementRuleTest {

    private final GuardPlacementRule rule = new GuardPlacementRule();

    @Test
    void vault01CumpleLaUbicacionDeGuardias() throws Exception {
        assertTrue(rule.check(RuleTestMaps.vault01()).isEmpty(),
                "los guardias de vault01 están a >= 9 de los spawns y >= 6 del Núcleo");
    }

    @Test
    void unGuardiaCercaDeUnSpawnViolaLaRegla() throws Exception {
        WorldMap map = RuleTestMaps.editedVault(g -> {
            // Mueve el guardia izquierdo a (col 3, fila 11), a 2 pasos de b.
            g[16][3] = '.';
            g[11][3] = 'G';
        });
        Violation v = rule.check(map).orElseThrow(
                () -> new AssertionError("el guardia a 2 pasos del spawn debe violar R8"));
        assertTrue(v.detail().contains("(3,11)"), "la violación señala al guardia: " + v);
    }

    @Test
    void unGuardiaCercaDelNucleoViolaLaRegla() throws Exception {
        WorldMap map = RuleTestMaps.editedVault(g -> {
            // Mueve el guardia derecho a (col 12, fila 9), a 3 pasos del Núcleo.
            g[16][27] = '.';
            g[16][3] = '.';
            g[9][12] = 'G';
        });
        Violation v = rule.check(map).orElseThrow(
                () -> new AssertionError("el guardia a 3 pasos del Núcleo debe violar R8"));
        assertTrue(v.detail().contains("(12,9)"), "la violación señala al guardia: " + v);
    }
}
