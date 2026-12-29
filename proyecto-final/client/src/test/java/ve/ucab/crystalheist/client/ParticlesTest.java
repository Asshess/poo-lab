package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests del pool de partículas (F4 fase 2, S3): los ráfagos siembran las
 * cantidades y tipos esperados, las partículas se mueven y mueren con su
 * vida, el pool nunca supera su capacidad, es determinista con semilla fija
 * y {@code reset} lo vacía.
 */
class ParticlesTest {

    private static final float EPS = 1e-6f;

    @Test
    void laCapacidadCeroESerieInvalida() {
        assertThrows(IllegalArgumentException.class, () -> new Particles(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new Particles(-5, 1));
    }

    @Test
    void burstBlockSiembraEscombrosDeSuTipo() {
        Particles p = new Particles(64, 1);
        p.burstBlock(3.5f, 4.5f);
        int vivas = 0;
        for (int i = 0; i < p.size(); i++) {
            if (p.alive(i)) {
                vivas++;
                assertEquals(Particles.KIND_BLOCK, p.kind(i), "todo escombro es KIND_BLOCK");
                assertTrue(p.alpha(i) > 0f && p.alpha(i) <= 1f);
                assertTrue(p.sizeTiles(i) > 0f, "el escombro tiene tamaño visible");
            }
        }
        assertEquals(12, vivas, "burstBlock siembra 12 escombros");
    }

    @Test
    void losRafagosSiembranSuCantidadYTipo() {
        Particles p = new Particles(256, 2);
        p.burstShot(1f, 1f, 1f, 0f);
        p.burstImpact(2f, 2f);
        p.burstExplosion(3f, 3f);
        int shots = 0;
        int impacts = 0;
        int explosions = 0;
        for (int i = 0; i < p.size(); i++) {
            if (!p.alive(i)) {
                continue;
            }
            switch (p.kind(i)) {
                case Particles.KIND_SHOT -> shots++;
                case Particles.KIND_IMPACT -> impacts++;
                case Particles.KIND_EXPLOSION -> explosions++;
                default -> { }
            }
        }
        assertEquals(5, shots, "burstShot siembra 5 fogonazos");
        assertEquals(7, impacts, "burstImpact siembra 7 chispas");
        assertEquals(16, explosions, "burstExplosion siembra 16 estallidos");
    }

    @Test
    void lasParticulasSeMuevenConSuVelocidad() {
        Particles p = new Particles(64, 3);
        p.burstShot(5f, 5f, 1f, 0f);
        float[] antesX = new float[p.size()];
        float[] antesY = new float[p.size()];
        for (int i = 0; i < p.size(); i++) {
            antesX[i] = p.px(i);
            antesY[i] = p.py(i);
        }
        p.update(0.1f);
        boolean algunoSeMovio = false;
        for (int i = 0; i < p.size(); i++) {
            if (p.alive(i) && (p.px(i) != antesX[i] || p.py(i) != antesY[i])) {
                algunoSeMovio = true;
            }
        }
        assertTrue(algunoSeMovio, "las partículas vivas se mueven con el dt");
    }

    @Test
    void lasParticulasMuerenAlAgotarSuVida() {
        Particles p = new Particles(64, 4);
        p.burstImpact(1f, 1f);
        // La vida máxima de un impacto es 0.4 s: tras 1 s todas deben morir.
        p.update(1f);
        for (int i = 0; i < p.size(); i++) {
            assertFalse(p.alive(i), "la partícula " + i + " debería estar muerta");
        }
        assertEquals(0f, p.alpha(0), EPS);
    }

    @Test
    void elPoolNuncaSuperaSuCapacidad() {
        Particles p = new Particles(16, 5);
        for (int k = 0; k < 20; k++) {
            p.burstExplosion(k, k); // 16 por ráfaga: llena el pool y desborda
        }
        int vivas = 0;
        for (int i = 0; i < p.size(); i++) {
            if (p.alive(i)) {
                vivas++;
            }
        }
        assertEquals(16, p.size(), "el pool conserva su capacidad fija");
        assertTrue(vivas <= 16, "nunca hay más partículas vivas que slots");
    }

    @Test
    void conLaMismaSemillaLaTrayectoriaEsIdentica() {
        Particles a = new Particles(64, 77);
        Particles b = new Particles(64, 77);
        a.burstExplosion(2f, 3f);
        b.burstExplosion(2f, 3f);
        for (int k = 0; k < 10; k++) {
            a.update(0.016f);
            b.update(0.016f);
        }
        for (int i = 0; i < a.size(); i++) {
            assertEquals(a.alive(i), b.alive(i), "estado distinto en el slot " + i);
            assertEquals(a.px(i), b.px(i), EPS, "trayectoria distinta en el slot " + i);
            assertEquals(a.py(i), b.py(i), EPS);
        }
    }

    @Test
    void dtNegativoNoEnveceNiMueve() {
        Particles p = new Particles(64, 6);
        p.burstImpact(1f, 1f);
        float y0 = -1f;
        for (int i = 0; i < p.size(); i++) {
            if (p.alive(i)) {
                y0 = p.py(i);
                break;
            }
        }
        p.update(-1f);
        boolean sigueViva = false;
        for (int i = 0; i < p.size(); i++) {
            if (p.alive(i)) {
                sigueViva = true;
                assertEquals(y0, p.py(i), EPS, "dt negativo no debe mover");
            }
        }
        assertTrue(sigueViva, "dt negativo no mata partículas");
    }

    /** M9 (doc 16 §M9): burstDash siembra 8 partículas KIND_DASH con
     *  tamaño y vida visibles (el polvo de la esquiva). */
    @Test
    void burstDashSiembraOchoPolvos() {
        Particles p = new Particles(64, 1);
        p.burstDash(3.5f, 4.5f);
        int vivas = 0;
        for (int i = 0; i < p.size(); i++) {
            if (p.alive(i)) {
                vivas++;
                assertEquals(Particles.KIND_DASH, p.kind(i), "todo el polvo es KIND_DASH");
                assertTrue(p.alpha(i) > 0f && p.alpha(i) <= 1f);
                assertTrue(p.sizeTiles(i) > 0f, "el polvo tiene tamaño visible");
            }
        }
        assertEquals(8, vivas, "burstDash siembra 8 partículas");
    }

    @Test
    void resetVaciaElPool() {
        Particles p = new Particles(64, 8);
        p.burstBlock(1f, 1f);
        p.reset();
        for (int i = 0; i < p.size(); i++) {
            assertFalse(p.alive(i), "reset mata todas las partículas");
        }
    }
}