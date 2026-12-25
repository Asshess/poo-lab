package ve.ucab.crystalheist.map;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * R2 — Rutas esenciales (plan 14 §6): caso que cumple ({@code vault01}) y
 * casos que la violan (spawn encerrado y zona de escape encerrada).
 */
class EssentialRoutesRuleTest {

    private final EssentialRoutesRule rule = new EssentialRoutesRule();

    @Test
    void vault01CumpleLasRutasEsenciales() throws Exception {
        assertTrue(rule.check(RuleTestMaps.vault01()).isEmpty(),
                "cada spawn llega al Núcleo y el Núcleo a cada zona en vault01");
    }

    @Test
    void unSpawnEncerradoViolaLaRutaAlNucleo() throws Exception {
        WorldMap map = RuleTestMaps.editedVault(g -> {
            // Encierra el spawn de P2 (col 3, fila 9) con muros en sus 4 lados.
            g[9][2] = '#';
            g[9][4] = '#';
            g[8][3] = '#';
            g[10][3] = '#';
        });
        Violation v = rule.check(map).orElseThrow(
                () -> new AssertionError("el spawn encerrado debe violar R2"));
        assertTrue(v.detail().contains("P2"), "la violación nombra al jugador afectado: " + v);
    }

    @Test
    void unaZonaEncerradaViolaLaRutaDelNucleo() throws Exception {
        WorldMap map = RuleTestMaps.editedVault(g -> {
            // Cierra los 3 accesos de la zona 2 (col 0, filas 8–10).
            g[8][1] = '#';
            g[9][1] = '#';
            g[10][1] = '#';
        });
        Violation v = rule.check(map).orElseThrow(
                () -> new AssertionError("la zona encerrada debe violar R2"));
        assertTrue(v.detail().contains("P2"), "la violación nombra al jugador afectado: " + v);
    }
}
