package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.net.HeroState;

/**
 * Tests de la parte pura de {@link OnlineView}: la opacidad con la que se
 * dibuja cada héroe (DoD fase 3, punto 7: el héroe dormido se ve translúcido).
 */
class OnlineViewTest {

    /**
     * Regresión (en vivo, F2 fase 3): la opacidad se decidía con
     * {@code alive}, pero un héroe dormido sigue vivo; debe decidirse por
     * estado para que DORMANT quede translúcido.
     */
    @Test
    void heroeDormidoOMuertoSeDibujaTranslúcidoYActivoOpaco() {
        assertEquals(1f, OnlineView.alphaFor(HeroState.ACTIVE), 1e-6f);
        assertEquals(0.4f, OnlineView.alphaFor(HeroState.DORMANT), 1e-6f,
                "el héroe dormido debe verse translúcido");
        assertEquals(0.4f, OnlineView.alphaFor(HeroState.DEAD), 1e-6f,
                "el héroe muerto debe verse translúcido");
    }
}
