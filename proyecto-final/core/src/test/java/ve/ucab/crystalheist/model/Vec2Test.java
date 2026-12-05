package ve.ucab.crystalheist.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

/** Tests de {@link Vec2}. */
class Vec2Test {

    @Test
    void sumaYRestaComponenteAPorComponente() {
        Vec2 a = new Vec2(1.5f, -2f);
        Vec2 b = new Vec2(0.5f, 3f);
        assertEquals(new Vec2(2f, 1f), a.plus(b));
        assertEquals(new Vec2(1f, -5f), a.minus(b));
    }

    @Test
    void escalarMultaAmbosComponentes() {
        assertEquals(new Vec2(-3f, 6f), new Vec2(1.5f, -3f).times(-2f));
    }

    @Test
    void longitudYDistancia() {
        assertEquals(5f, new Vec2(3f, 4f).length(), 1e-4f);
        assertEquals(5f, new Vec2(0, 0).distanceTo(new Vec2(3f, 4f)), 1e-4f);
    }

    @Test
    void normalizarDaVectorUnitario() {
        Vec2 n = new Vec2(3f, 4f).normalized();
        assertEquals(1f, n.length(), 1e-4f);
    }

    @Test
    void normalizarVectorCeroDaCeroYNoExplota() {
        assertSame(Vec2.ZERO, Vec2.ZERO.normalized());
    }

    @Test
    void movimientoDiagonalNormalizadoNoEsMasRapidoQueCardinal() {
        // El mismo paso de tiempo con el vector normalizado debe recorrer 1
        // casilla, no raiz(2) (evita la diagonal más rápida).
        Vec2 pasoDiagonal = new Vec2(1, 1).normalized().times(1f);
        assertEquals(1f, pasoDiagonal.length(), 1e-4f);
    }
}
