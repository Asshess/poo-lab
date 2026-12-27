package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests de la niebla de guerra simple (F3 fase 6, decisión 10): la regla
 * es «cerca del héroe se ve, lejos se oscurece, y entre medias la rampa
 * no baja nunca». Caso que la viola: oscurecer la casilla del propio
 * héroe (alphaAt(0) &gt; 0) o una rampa no monótona; el que la cumple:
 * los tres tramos (pleno, rampa, máximo) con sus fronteras exactas.
 */
class FogOfWarTest {

    @Test
    void dentroDelRadioCompletoNoSeOscurece() {
        assertEquals(0f, FogOfWar.alphaAt(0f), 1e-6f,
                "la casilla del héroe no puede oscurecerse (se vería a sí mismo tapado)");
        assertEquals(0f, FogOfWar.alphaAt(FogOfWar.RADIUS_FULL), 1e-6f,
                "la frontera del radio completo sigue visible");
    }

    @Test
    void fueraDelRadioMaximoOscureceAlMaximo() {
        assertEquals(FogOfWar.MAX_ALPHA, FogOfWar.alphaAt(FogOfWar.RADIUS_MAX), 1e-6f,
                "la frontera del radio máximo ya está al máximo");
        assertEquals(FogOfWar.MAX_ALPHA, FogOfWar.alphaAt(FogOfWar.RADIUS_MAX + 50f), 1e-6f,
                "lejos del héroe el oscurecimiento no crece más");
    }

    @Test
    void entreMediasLaRampaSubeDeFormaMonotona() {
        float anterior = -1f;
        for (float d = FogOfWar.RADIUS_FULL; d <= FogOfWar.RADIUS_MAX; d += 0.5f) {
            float alpha = FogOfWar.alphaAt(d);
            assertTrue(alpha >= anterior, "la niebla no puede aclararse al alejarse");
            assertTrue(alpha >= 0f && alpha <= FogOfWar.MAX_ALPHA,
                    "la opacidad vive en [0, MAX_ALPHA]");
            anterior = alpha;
        }
        // punto medio exacto: la rampa es lineal entre las dos fronteras
        float medio = (FogOfWar.RADIUS_FULL + FogOfWar.RADIUS_MAX) / 2f;
        assertEquals(FogOfWar.MAX_ALPHA / 2f, FogOfWar.alphaAt(medio), 1e-4f,
                "a mitad de camino la opacidad es la mitad del máximo");
    }
}