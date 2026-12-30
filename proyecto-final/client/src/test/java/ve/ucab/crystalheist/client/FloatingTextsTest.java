package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests de los textos flotantes (F4 fase 2, A8): el texto se siembra con su
 * tipo, sube (Y del modelo disminuye), se desvanece linealmente y muere al
 * agotar su vida; los textos vacíos se ignoran y el pool tiene cota fija.
 */
class FloatingTextsTest {

    private static final float EPS = 1e-6f;

    @Test
    void laCapacidadCeroESerieInvalida() {
        assertThrows(IllegalArgumentException.class, () -> new FloatingTexts(0));
    }

    @Test
    void elTextoSeSiembraConSuTipoYPosicion() {
        FloatingTexts f = new FloatingTexts(8);
        f.spawn("-12", 3.5f, 4.5f, FloatingTexts.KIND_DAMAGE);
        assertEquals(1, vivas(f), "un spawn siembra un texto");
        int i = primerSlotVivo(f);
        assertEquals("-12", f.text(i));
        assertEquals(FloatingTexts.KIND_DAMAGE, f.kind(i));
        assertEquals(3.5f, f.x(i), EPS);
        assertEquals(4.5f, f.y(i), EPS);
        assertEquals(1f, f.alpha(i), EPS, "recién nacido: opacidad máxima");
    }

    @Test
    void elTextoSubeYCaeSuOpacidad() {
        FloatingTexts f = new FloatingTexts(8);
        f.spawn("cristal +1", 2f, 6f, FloatingTexts.KIND_CRYSTAL);
        int i = 0;
        float y0 = f.y(i);
        f.update(0.3f);
        assertTrue(f.y(i) < y0, "el texto sube: Y del modelo disminuye");
        assertEquals(y0 - FloatingTexts.RISE_TILES_PER_SEC * 0.3f, f.y(i), EPS);
        assertTrue(f.alpha(i) < 1f, "la opacidad baja con la vida");
        assertEquals(1f - 0.3f / FloatingTexts.LIFETIME_SECONDS, f.alpha(i), EPS);
    }

    @Test
    void elTextoMuereAlAgotarSuVida() {
        FloatingTexts f = new FloatingTexts(8);
        f.spawn("-5", 1f, 1f, FloatingTexts.KIND_DAMAGE);
        f.update(FloatingTexts.LIFETIME_SECONDS + 0.1f);
        assertFalse(f.alive(0), "el texto muere al agotar la vida");
        assertNull(f.text(0), "el slot queda limpio");
        assertEquals(0, vivas(f));
    }

    @Test
    void losTextosVaciosSeIgnoran() {
        FloatingTexts f = new FloatingTexts(8);
        f.spawn(null, 1f, 1f, FloatingTexts.KIND_DAMAGE);
        f.spawn("", 1f, 1f, FloatingTexts.KIND_DAMAGE);
        f.spawn("   ", 1f, 1f, FloatingTexts.KIND_DAMAGE);
        assertEquals(0, vivas(f), "null/vacío/blanco no siembran texto");
    }

    @Test
    void elPoolRespetaSuCotaFija() {
        FloatingTexts f = new FloatingTexts(4);
        for (int k = 0; k < 10; k++) {
            f.spawn("-" + k, k, k, FloatingTexts.KIND_DAMAGE);
        }
        assertEquals(4, f.size(), "la capacidad es fija");
        assertTrue(vivas(f) <= 4, "nunca hay más textos vivos que slots");
    }

    @Test
    void dtNegativoNoEnveceNiMueve() {
        FloatingTexts f = new FloatingTexts(8);
        f.spawn("-5", 1f, 2f, FloatingTexts.KIND_DAMAGE);
        f.update(-1f);
        assertTrue(f.alive(0), "dt negativo no mata");
        assertEquals(2f, f.y(0), EPS, "dt negativo no mueve");
        assertEquals(1f, f.alpha(0), EPS);
    }

    @Test
    void resetVaciaElPool() {
        FloatingTexts f = new FloatingTexts(8);
        f.spawn("-5", 1f, 1f, FloatingTexts.KIND_DAMAGE);
        f.reset();
        assertEquals(0, vivas(f));
        assertNull(f.text(0));
    }

    private static int vivas(FloatingTexts f) {
        int n = 0;
        for (int i = 0; i < f.size(); i++) {
            if (f.alive(i)) {
                n++;
            }
        }
        return n;
    }

    private static int primerSlotVivo(FloatingTexts f) {
        for (int i = 0; i < f.size(); i++) {
            if (f.alive(i)) {
                return i;
            }
        }
        throw new AssertionError("no hay ningún texto vivo");
    }
}