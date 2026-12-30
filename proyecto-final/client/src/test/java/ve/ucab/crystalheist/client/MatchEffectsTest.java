package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ve.ucab.crystalheist.guard.GuardStateType;
import org.junit.jupiter.api.Test;

/**
 * Tests de la fachada de efectos (F4 fase 2): los ganchos semánticos
 * activan los componentes correctos (destello y sacudida solo en el héroe
 * local, textos con su tipo, partículas de su ráfaga, rebotes solo en las
 * transiciones de guardia), {@code reset} lo limpia todo y la barra con
 * retraso se cablea. No se toca el dibujo (requiere GL): la lógica es la de
 * las clases puras, orquestada aquí.
 */
class MatchEffectsTest {

    private static final float EPS = 1e-6f;

    @Test
    void elDanoLocalDestellaSacudeYNumera() {
        MatchEffects fx = new MatchEffects(1);
        fx.onHeroDamaged(3.5f, 4.5f, 12, true);
        assertTrue(fx.flash().active(), "el daño local destella (S1)");
        assertEquals(MatchEffects.TRAUMA_ON_DAMAGE, fx.shake().trauma(), EPS,
                "el daño local sacude (S2)");
        int slot = primerTextoVivo(fx);
        assertEquals("-12", fx.floatingTexts().text(slot), "A8: número de daño");
        assertEquals(FloatingTexts.KIND_DAMAGE, fx.floatingTexts().kind(slot));
        assertEquals(3.5f, fx.floatingTexts().x(slot), EPS);
        assertTrue(hayParticulasDeTipo(fx, Particles.KIND_IMPACT),
                "chispas de impacto en la víctima");
    }

    @Test
    void elDanoRemotoSoloNumeraYSiembra() {
        MatchEffects fx = new MatchEffects(2);
        fx.onHeroDamaged(7.0f, 2.0f, 8, false);
        assertFalse(fx.flash().active(), "el daño ajeno no destella mi pantalla");
        assertEquals(0f, fx.shake().trauma(), EPS, "el daño ajeno no sacude mi cámara");
        assertEquals("-8", fx.floatingTexts().text(primerTextoVivo(fx)));
        assertTrue(hayParticulasDeTipo(fx, Particles.KIND_IMPACT));
    }

    @Test
    void laMuerteLocalSacudeFuerte() {
        MatchEffects fx = new MatchEffects(3);
        fx.onHeroDied(1f, 1f, true);
        assertEquals(MatchEffects.TRAUMA_ON_DEATH, fx.shake().trauma(), EPS);
        fx.onHeroDied(1f, 1f, false);
        assertEquals(MatchEffects.TRAUMA_ON_DEATH, fx.shake().trauma(), EPS,
                "la muerte ajena no sacude");
    }

    @Test
    void laTrampaSacudeMasQueElDanoYSiembraEstallido() {
        MatchEffects fx = new MatchEffects(4);
        fx.onTrapExploded(2, 5);
        assertEquals(MatchEffects.TRAUMA_ON_TRAP, fx.shake().trauma(), EPS);
        assertTrue(MatchEffects.TRAUMA_ON_TRAP > MatchEffects.TRAUMA_ON_DAMAGE,
                "la trampa es el golpe más fuerte (S2)");
        assertTrue(hayParticulasDeTipo(fx, Particles.KIND_EXPLOSION),
                "estallido ámbar en la casilla de la trampa");
    }

    @Test
    void elBloqueRotoSiembraEscombrosYSinSacudida() {
        MatchEffects fx = new MatchEffects(5);
        fx.onBlockDestroyed(4, 6);
        assertTrue(hayParticulasDeTipo(fx, Particles.KIND_BLOCK));
        assertEquals(0f, fx.shake().trauma(), EPS,
                "romper un bloque no sacude (S2 solo daño y trampa)");
    }

    @Test
    void elDisparoSiembraFogonazo() {
        MatchEffects fx = new MatchEffects(6);
        fx.onShot(3f, 3f, 1f, 0f);
        assertTrue(hayParticulasDeTipo(fx, Particles.KIND_SHOT));
    }

    @Test
    void laRecogidaNumeraElCristal() {
        MatchEffects fx = new MatchEffects(7);
        fx.onCrystalPicked(5f, 5f);
        int slot = primerTextoVivo(fx);
        assertEquals("cristal +1", fx.floatingTexts().text(slot));
        assertEquals(FloatingTexts.KIND_CRYSTAL, fx.floatingTexts().kind(slot));
    }

    @Test
    void elReboteDeGuardiaSoloEnLasTransiciones() {
        MatchEffects fx = new MatchEffects(8);
        fx.onGuardState(1, GuardStateType.PATROL);
        assertNull(fx.bounceOf(1), "Patrulla no crea rebote");
        fx.onGuardState(2, GuardStateType.CHASE);
        assertNotNull(fx.bounceOf(2), "Persecución dispara el rebote (S9)");
        assertTrue(fx.bounceOf(2).active());
        fx.onGuardState(2, GuardStateType.CHASE); // estado repetido
        assertTrue(fx.bounceOf(2).active());
        fx.update(AlertBounce.DURATION_SECONDS + 0.1f); // el rebote termina
        assertFalse(fx.bounceOf(2).active());
        fx.onGuardState(2, GuardStateType.SEARCH); // otra transición: rebote nuevo
        assertTrue(fx.bounceOf(2).active(), "Búsqueda también rebota");
        fx.onGuardState(3, null); // estado desconocido: se ignora
        assertNull(fx.bounceOf(3));
    }

    @Test
    void laBarraConRetrasoSeCablea() {
        MatchEffects fx = new MatchEffects(9);
        assertEquals(1f, fx.hpTrailFraction(), EPS);
        fx.setHpTarget(0.5f);
        // Espera (0.35 s) + descenso de 0.5 fracciones a 0.6/s (0.83 s):
        // con 2 s de descenso la copia ya tocó el objetivo.
        fx.update(HpBarTrail.DELAY_SECONDS + 2f);
        assertEquals(0.5f, fx.hpTrailFraction(), EPS,
                "la copia alcanza el objetivo tras la espera");
    }

    @Test
    void updateEnveceTodosLosEfectos() {
        MatchEffects fx = new MatchEffects(10);
        fx.onHeroDamaged(1f, 1f, 5, true);
        fx.onGuardState(1, GuardStateType.CHASE);
        fx.update(DamageFlash.FLASH_SECONDS + 0.01f);
        assertFalse(fx.flash().active(), "el destello envejece con update");
        fx.update(AlertBounce.DURATION_SECONDS + 0.01f);
        assertFalse(fx.bounceOf(1).active(), "el rebote envejece con update");
    }

    @Test
    void resetLimpiaTodosLosComponentes() {
        MatchEffects fx = new MatchEffects(11);
        fx.onHeroDamaged(1f, 1f, 5, true);
        fx.onTrapExploded(2, 2);
        fx.onGuardState(1, GuardStateType.CHASE);
        fx.setHpTarget(0.3f);
        fx.update(0.016f);
        fx.reset();
        assertFalse(fx.flash().active());
        assertEquals(0f, fx.shake().trauma(), EPS);
        assertEquals(0f, fx.shake().offsetX(), EPS);
        assertEquals(1f, fx.hpTrailFraction(), EPS);
        assertNull(fx.bounceOf(1), "los rebotes de guardia se limpian");
        int vivas = 0;
        for (int i = 0; i < fx.floatingTexts().size(); i++) {
            if (fx.floatingTexts().alive(i)) {
                vivas++;
            }
        }
        assertEquals(0, vivas, "los textos flotantes se limpian");
        for (int i = 0; i < fx.particles().size(); i++) {
            assertFalse(fx.particles().alive(i), "las partículas se limpian");
        }
    }

    @Test
    void losGanchosNoTocanLaSimulacion() {
        // Regla 1 de AGENTS.md: los efectos son display. Esta prueba es
        // documental: la fachada no recibe ni modifica estado del juego —
        // solo posiciones y números que las vistas ya leyeron.
        MatchEffects fx = new MatchEffects(12);
        fx.onHeroDamaged(0f, 0f, 999, true);
        fx.onTrapExploded(0, 0);
        fx.onGuardState(99, GuardStateType.CHASE);
        // Nada más que comprobar: constructores y ganchos no lanzan y el
        // estado queda coherente (los traumas se acumulan y se aplastan a 1).
        assertEquals(1f, fx.shake().trauma(), EPS,
                "daño + trampa saturan el trauma (tope 1)");
    }

    /** M9 (doc 16 §M9): la esquiva pinta polvo (KIND_DASH) en la posición
     *  del salto; el servidor manda el evento DASH_USED, la vista solo
     *  dibuja. */
    @Test
    void elDashSiembraPolvoDeSuTipo() {
        MatchEffects fx = new MatchEffects(4);
        fx.onDash(3f, 4f);
        assertTrue(hayParticulasDeTipo(fx, Particles.KIND_DASH),
                "el dash siembra partículas KIND_DASH");
    }

    private static boolean hayParticulasDeTipo(MatchEffects fx, int kind) {
        for (int i = 0; i < fx.particles().size(); i++) {
            if (fx.particles().alive(i) && fx.particles().kind(i) == kind) {
                return true;
            }
        }
        return false;
    }

    private static int primerTextoVivo(MatchEffects fx) {
        for (int i = 0; i < fx.floatingTexts().size(); i++) {
            if (fx.floatingTexts().alive(i)) {
                return i;
            }
        }
        throw new AssertionError("no hay ningún texto flotante vivo");
    }
}