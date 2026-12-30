package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests de la niebla de guerra (F3 fase 6, decisión 10; luces en F4 fase 3,
 * A1): la regla base es «cerca del héroe se ve, lejos se oscurece, y entre
 * medias la rampa no baja nunca». Caso que la viola: oscurecer la casilla
 * del propio héroe (alphaAt(0) &gt; 0) o una rampa no monótona; el que la
 * cumple: los tres tramos (pleno, rampa, máximo) con sus fronteras exactas.
 *
 * <p>Las luces (A1) añaden: una fuente abre un agujero cuyo centro queda
 * despejado (opacidad 0) y cuyo borde vuelve a la niebla base; sin luces la
 * opacidad es la base; un radio ≤ 0 (rivales sin brillo) no abre agujero —
 * así un rival camuflado lejos queda tapado—; y el Núcleo pulsa con seno
 * entre {@code BASE - AMP} y {@code BASE + AMP}.</p>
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

    // ---- A1 (F4 fase 3): luces ------------------------------------------------

    @Test
    void unaLuzDespejaSuCentroYDevuelveLaNieblaEnElBorde() {
        // casilla a 8 del héroe (rampa: (8-6)/(10-6)*0.8 = 0.4) con una luz
        // de radio 2 centrada en la casilla: el centro queda a 0 y el borde
        // de la luz vuelve a la niebla base.
        float distHero = 8f;
        float base = FogOfWar.alphaAt(distHero);
        assertEquals(0.4f, base, 1e-4f, "precondición: la rampa base en 8 casillas");

        FogOfWar.Light luz = new FogOfWar.Light(8f, 8f, 2f);
        // centro de la luz (d=0): opacidad 0 (agujero completo)
        assertEquals(0f, FogOfWar.alphaAt(distHero, 8f, 8f, List.of(luz)), 1e-4f,
                "el centro de una luz despeja la niebla");
        // a la mitad del radio (d=1): opacidad base * 0.5
        assertEquals(base * 0.5f, FogOfWar.alphaAt(distHero, 9f, 8f, List.of(luz)), 1e-4f,
                "a mitad de radio la opacidad baja a la mitad");
        // en el borde del radio (d=2): opacidad = base (la luz ya no restó)
        assertEquals(base, FogOfWar.alphaAt(distHero, 10f, 8f, List.of(luz)), 1e-4f,
                "en el borde de la luz se recupera la niebla base");
    }

    @Test
    void sinLucesLaOpacidadEsLaRampaBase() {
        float distHero = 8f;
        assertEquals(FogOfWar.alphaAt(distHero),
                FogOfWar.alphaAt(distHero, 3f, 4f, List.of()), 1e-6f,
                "sin fuentes de luz la niebla es la rampa base");
        assertEquals(FogOfWar.alphaAt(distHero),
                FogOfWar.alphaAt(distHero, 3f, 4f, null), 1e-6f,
                "lista nula tolerada = sin luces");
    }

    @Test
    void unaLuzDeRadioCeroNoAbreAgujero() {
        // el caso «rival sin brillo» (camuflado → glowRadius 0): no despeja.
        float distHero = 8f;
        FogOfWar.Light sinBrillo = new FogOfWar.Light(8f, 8f, 0f);
        assertEquals(FogOfWar.alphaAt(distHero),
                FogOfWar.alphaAt(distHero, 8f, 8f, List.of(sinBrillo)), 1e-6f,
                "un radio ≤ 0 (sin brillo) deja la niebla intacta: el rival queda tapado");
    }

    @Test
    void laLuzMasCercanaGana() {
        // dos luces sobre la misma casilla: manda la que despeja más (menor punch).
        float distHero = 9f;
        FogOfWar.Light lejana = new FogOfWar.Light(0f, 0f, 2f);   // d grande → punch ~1
        FogOfWar.Light cercana = new FogOfWar.Light(9f, 9f, 4f);  // d=0 en la casilla → punch 0
        float alpha = FogOfWar.alphaAt(distHero, 9f, 9f, List.of(lejana, cercana));
        assertEquals(0f, alpha, 1e-4f, "la luz cuyo centro pisa la casilla la despeja del todo");
    }

    @Test
    void dentroDelRadioCompletoLaLuzNoCambiaNada() {
        // dentro de RADIUS_FULL la niebla base ya es 0; una luz no la sube.
        assertEquals(0f, FogOfWar.alphaAt(3f, 3f, 3f,
                List.of(new FogOfWar.Light(20f, 20f, 2f))), 1e-6f,
                "una luz no puede oscurecer lo que ya se ve");
    }

    @Test
    void elNucleoPulsaConSenoEntreBaseMenosYMasAmplitud() {
        float min = FogOfWar.CORE_LIGHT_BASE - FogOfWar.CORE_LIGHT_AMP;
        float max = FogOfWar.CORE_LIGHT_BASE + FogOfWar.CORE_LIGHT_AMP;
        for (float s = 0f; s <= 4f; s += 0.05f) {
            float r = FogOfWar.coreLightRadius(s);
            assertTrue(r >= min - 1e-4f && r <= max + 1e-4f,
                    "el radio del Núcleo vive entre [" + min + ", " + max + "]");
        }
        // fronteras exactas del seno: en t=0 (seno 0) el radio es la base...
        assertEquals(FogOfWar.CORE_LIGHT_BASE, FogOfWar.coreLightRadius(0f), 1e-4f,
                "en fase 0 el resplandor está en su base");
        // ...y un cuarto de período está en el pico (seno 1).
        float pico = FogOfWar.coreLightRadius(FogOfWar.CORE_LIGHT_PERIOD_SECONDS / 4f);
        assertEquals(max, pico, 1e-3f, "un cuarto de período alcanza el pico del seno");
    }
}