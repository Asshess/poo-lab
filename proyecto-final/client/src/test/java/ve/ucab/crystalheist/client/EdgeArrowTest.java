package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests de la flecha de borde (F4 fase 3, A3): la dirección y la colocación
 * en el borde. Caso que la viola: una flecha hacia un objetivo que ya se ve
 * (visible=true con el objetivo en pantalla), o un ángulo/borde equivocado
 * (p. ej. apuntar a la derecha con 180°); el que la cumple: el objetivo en
 * pantalla no dibuja flecha, y cada dirección cardinal coloca la flecha en
 * el borde correcto con su ángulo (convención atan2 en Y-up: 0° derecha,
 * 90° arriba, ±180° izquierda, −90° abajo).
 */
class EdgeArrowTest {

    private static final float W = 800f;
    private static final float H = 600f;
    private static final float M = 24f;
    private static final float SRC_X = 400f; // héroe centrado
    private static final float SRC_Y = 300f;

    @Test
    void unObjetivoEnPantallaNoDibujaFlecha() {
        EdgeArrow.Placement p = EdgeArrow.forTarget(SRC_X, SRC_Y, 500f, 400f, W, H, M);
        assertFalse(p.visible(), "si la zona se ve en pantalla, la flecha estorba: no se dibuja");
    }

    @Test
    void objetivoAFueraADerechaFlechaEnElBordeDerechoAnguloCero() {
        EdgeArrow.Placement p = EdgeArrow.forTarget(SRC_X, SRC_Y, 2000f, SRC_Y, W, H, M);
        assertTrue(p.visible());
        assertEquals(0f, p.angleDeg(), 1e-3f, "derecha = 0°");
        assertEquals(W - M, p.x(), 1e-2f, "la flecha queda en el borde derecho insetado");
        assertEquals(SRC_Y, p.y(), 1e-2f, "a la altura del origen (rayo horizontal)");
    }

    @Test
    void objetivoAFueraArribaFlechaEnElBordeSuperiorAngulo90() {
        EdgeArrow.Placement p = EdgeArrow.forTarget(SRC_X, SRC_Y, SRC_X, 2000f, W, H, M);
        assertTrue(p.visible());
        assertEquals(90f, p.angleDeg(), 1e-3f, "arriba (Y-up) = 90°");
        assertEquals(H - M, p.y(), 1e-2f, "la flecha queda en el borde superior insetado");
        assertEquals(SRC_X, p.x(), 1e-2f);
    }

    @Test
    void objetivoAFueraALaIzquierdaFlechaEnElBordeIzquierdoAngulo180() {
        EdgeArrow.Placement p = EdgeArrow.forTarget(SRC_X, SRC_Y, -1000f, SRC_Y, W, H, M);
        assertTrue(p.visible());
        assertEquals(180f, Math.abs(p.angleDeg()), 1e-3f, "izquierda = ±180°");
        assertEquals(M, p.x(), 1e-2f, "la flecha queda en el borde izquierdo insetado");
    }

    @Test
    void objetivoAFueraAbajoFlechaEnElBordeInferiorAnguloMenos90() {
        EdgeArrow.Placement p = EdgeArrow.forTarget(SRC_X, SRC_Y, SRC_X, -1000f, W, H, M);
        assertTrue(p.visible());
        assertEquals(-90f, p.angleDeg(), 1e-3f, "abajo (Y-up) = −90°");
        assertEquals(M, p.y(), 1e-2f, "la flecha queda en el borde inferior insetado");
    }

    @Test
    void laFlechaSiempreQuedaDentroDelRectanguloInsetado() {
        // varios objetivos fuera de pantalla: la colocación nunca se sale del
        // rectángulo [M, W-M]×[M, H-M] (ni en esquinas ni en diagonales).
        float[][] objetivos = {
            {2000f, 2000f}, {-1000f, -1000f}, {2000f, -1000f}, {-1000f, 2000f},
            {5000f, SRC_Y}, {SRC_X, 5000f},
        };
        for (float[] o : objetivos) {
            EdgeArrow.Placement p = EdgeArrow.forTarget(SRC_X, SRC_Y, o[0], o[1], W, H, M);
            assertTrue(p.visible(), "objetivo fuera de pantalla → flecha visible");
            assertTrue(p.x() >= M - 1e-3f && p.x() <= W - M + 1e-3f,
                    "X dentro del rectángulo insetado para objetivo " + java.util.Arrays.toString(o));
            assertTrue(p.y() >= M - 1e-3f && p.y() <= H - M + 1e-3f,
                    "Y dentro del rectángulo insetado para objetivo " + java.util.Arrays.toString(o));
            assertTrue(p.angleDeg() >= -180f && p.angleDeg() <= 180f,
                    "el ángulo vive en [-180, 180]");
        }
    }

    @Test
    void unaDiagonalApuntaAlCuadranteCorrecto() {
        // objetivo arriba-derecha: ángulo entre 0° y 90° (cuadrante I).
        EdgeArrow.Placement p = EdgeArrow.forTarget(SRC_X, SRC_Y, 2000f, 2000f, W, H, M);
        assertTrue(p.angleDeg() > 0f && p.angleDeg() < 90f,
                "arriba-derecha cae en el cuadrante I (0°<θ<90°), fue " + p.angleDeg());
        // objetivo abajo-izquierda: ángulo entre −180° y −90° (cuadrante III).
        EdgeArrow.Placement q = EdgeArrow.forTarget(SRC_X, SRC_Y, -2000f, -2000f, W, H, M);
        assertTrue(q.angleDeg() < -90f && q.angleDeg() > -180f,
                "abajo-izquierda cae en el cuadrante III (−180°<θ<−90°), fue " + q.angleDeg());
    }
}