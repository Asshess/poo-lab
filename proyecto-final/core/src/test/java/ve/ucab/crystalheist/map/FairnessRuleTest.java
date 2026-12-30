package ve.ucab.crystalheist.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * R3 y R4 — Justicia (plan 14 §6): caso que cumple ({@code vault01}) y
 * caso que viola la tolerancia para cada magnitud.
 */
class FairnessRuleTest {

    private final FairnessRule ida = FairnessRule.ida();
    private final FairnessRule entrega = FairnessRule.entrega();

    @Test
    void vault01CumpleLaJusticiaDeIdaYDeEntrega() throws Exception {
        WorldMap map = RuleTestMaps.vault01();
        assertTrue(ida.check(map).isEmpty(),
                "spawn→Núcleo de vault01: diferencia dentro de la tolerancia 2");
        assertTrue(entrega.check(map).isEmpty(),
                "Núcleo→zona de vault01: diferencia dentro de la tolerancia 3");
        assertEquals("R3", ida.id());
        assertEquals("R4", entrega.id());
    }

    @Test
    void idaViolaSiUnSpawnQuedaPegadoAlNucleo() throws Exception {
        WorldMap map = RuleTestMaps.editedVault(g -> {
            // Mueve el spawn de P1 de (col 15, fila 1) a (col 15, fila 8),
            // a 1 paso del Núcleo: P1 vs P2/P3 difieren más de 2.
            g[1][15] = '.';
            g[8][15] = 'a';
        });
        Violation v = ida.check(map).orElseThrow(
                () -> new AssertionError("la distancia desigual spawn→Núcleo debe violar R3"));
        assertEquals("R3", v.rule());
    }

    @Test
    void entregaViolaSiUnaZonaQuedaPegadaAlNucleo() throws Exception {
        WorldMap map = RuleTestMaps.editedVault(g -> {
            // Mueve la zona 1 del borde superior a 1 paso del Núcleo.
            g[0][14] = '.';
            g[0][15] = '.';
            g[0][16] = '.';
            g[8][15] = '1';
            g[8][16] = '1';
            g[8][17] = '1';
        });
        Violation v = entrega.check(map).orElseThrow(
                () -> new AssertionError("la distancia desigual Núcleo→zona debe violar R4"));
        assertEquals("R4", v.rule());
    }
}
