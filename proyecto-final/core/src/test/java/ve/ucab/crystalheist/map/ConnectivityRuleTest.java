package ve.ucab.crystalheist.map;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * R1 — Conectividad total (plan 14 §6): caso que cumple ({@code vault01}) y
 * caso que la viola (una casilla de piso aislada por muros).
 */
class ConnectivityRuleTest {

    private final ConnectivityRule rule = new ConnectivityRule();

    @Test
    void vault01CumpleLaConectividad() throws Exception {
        assertTrue(rule.check(RuleTestMaps.vault01()).isEmpty(),
                "todas las casillas libres de vault01 se alcanzan desde el Núcleo");
    }

    @Test
    void unaCeldaAisladaViolaLaConectividad() throws Exception {
        WorldMap map = RuleTestMaps.editedVault(g -> {
            // Encierra la casilla (col 5, fila 17): sus 4 vecinos son muro.
            g[16][5] = '#';
            g[17][4] = '#';
            g[17][6] = '#';
        });
        assertTrue(rule.check(map).isPresent(),
                "una casilla libre sin camino al Núcleo debe violar R1");
    }
}
