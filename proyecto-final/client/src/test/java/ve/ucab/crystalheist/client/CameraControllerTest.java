package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Tests de la {@link CameraController}: seguir al héroe y recortar al
 * mapa (decisión 10: ventana 768×448, mapa vault01 992×608 lógicos).
 */
class CameraControllerTest {

    /** Mapa vault01 a 32 px/casilla: 992×608. */
    private static final float MUNDO_W = 992f;
    private static final float MUNDO_H = 608f;
    private static final float VISTA_W = 768f;
    private static final float VISTA_H = 448f;

    @Test
    void alCentroDelMundoLaCamaraCentraAlHeroe() {
        CameraController cam = new CameraController();
        cam.follow(MUNDO_W / 2f, MUNDO_H / 2f, MUNDO_W, MUNDO_H, VISTA_W, VISTA_H);
        assertEquals((MUNDO_W - VISTA_W) / 2f, cam.x(), 0.01f,
                "con el héroe al centro, la cámara debe centrarse");
        assertEquals((MUNDO_H - VISTA_H) / 2f, cam.y(), 0.01f);
    }

    @Test
    void enElBordeDerechoLaCamaraSeRecortaAlMapa() {
        CameraController cam = new CameraController();
        cam.follow(MUNDO_W - 10f, MUNDO_H / 2f, MUNDO_W, MUNDO_H, VISTA_W, VISTA_H);
        assertEquals(MUNDO_W - VISTA_W, cam.x(), 0.01f,
                "la cámara no debe mostrar lo que hay fuera del mapa a la derecha");
    }

    @Test
    void enElBordeIzquierdoLaCamaraNoSePoneNegativa() {
        CameraController cam = new CameraController();
        cam.follow(10f, MUNDO_H / 2f, MUNDO_W, MUNDO_H, VISTA_W, VISTA_H);
        assertEquals(0f, cam.x(), 0.01f,
                "la cámara no debe mostrar lo que hay fuera del mapa a la izquierda");
    }

    @Test
    void enLaParteSuperiorLaCamaraNoSePoneNegativaEnY() {
        CameraController cam = new CameraController();
        cam.follow(MUNDO_W / 2f, 5f, MUNDO_W, MUNDO_H, VISTA_W, VISTA_H);
        assertEquals(0f, cam.y(), 0.01f);
    }

    @Test
    void enLaParteInferiorLaCamaraSeRecortaAbajo() {
        CameraController cam = new CameraController();
        cam.follow(MUNDO_W / 2f, MUNDO_H - 5f, MUNDO_W, MUNDO_H, VISTA_W, VISTA_H);
        assertEquals(MUNDO_H - VISTA_H, cam.y(), 0.01f,
                "la cámara no debe mostrar lo que hay fuera del mapa abajo");
    }

    @Test
    void sigueAlHeroeCuandoSeMueveDentroDelMapa() {
        CameraController cam = new CameraController();
        cam.follow(500f, 300f, MUNDO_W, MUNDO_H, VISTA_W, VISTA_H);
        float x1 = cam.x();
        float y1 = cam.y();
        cam.follow(600f, 350f, MUNDO_W, MUNDO_H, VISTA_W, VISTA_H);
        assertEquals(100f, cam.x() - x1, 0.01f,
                "si el héroe se desplaza 100 px, la cámara se desplaza 100 px");
        assertEquals(50f, cam.y() - y1, 0.01f);
    }

    @Test
    void siElMundoEsMasChicoQueLaVistaSeCentra() {
        CameraController cam = new CameraController();
        cam.follow(50f, 50f, 400f, 300f, 768f, 448f);
        assertEquals((400f - 768f) / 2f, cam.x(), 0.01f,
                "con mundo < vista, el eje X se centra (offset negativo)");
        assertEquals((300f - 448f) / 2f, cam.y(), 0.01f);
    }
}
