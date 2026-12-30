package ve.ucab.crystalheist.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Tests de {@link Rect}. */
class RectTest {

    private static final Rect A = new Rect(0, 0, 2, 2);
    private static final Rect JUNTO = new Rect(2, 0, 2, 2);
    private static final Rect APESTADO = new Rect(3, 0, 2, 2);

    @Test
    void contienePuntoDentroYEnElBorde() {
        assertTrue(A.contains(1, 1));
        assertTrue(A.contains(2, 0), "el borde cuenta como contenido");
    }

    @Test
    void noContienePuntoFuera() {
        assertFalse(A.contains(2.01f, 1));
        assertFalse(A.contains(1, -0.01f));
    }

    @Test
    void seIntersecanSiSeSobrepone() {
        assertTrue(A.intersects(new Rect(1, 1, 2, 2)));
    }

    @Test
    void tocarseEnElBordeNoCuentaComoInterseccion() {
        // Decisión: intersección estricta; tocar el borde basta para colisión
        // de entidad-celda, pero aquí se define que hay que superponerse.
        assertFalse(A.intersects(JUNTO));
    }

    @Test
    void separadosNoSeIntersecan() {
        assertFalse(A.intersects(APESTADO));
    }

    @Test
    void centroDelRectangulo() {
        assertEquals(new Vec2(1, 1), A.center());
    }
}
