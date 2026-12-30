package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.Test;

/**
 * Tests de los indicadores de efectos (F3 fase 6, diferidos de la fase 4):
 * la regla es «un efecto se indica solo si está activo, en el orden fijo
 * booster → supercargador → camuflaje». Caso que la viola: un efecto
 * inactivo en la lista (parpadeo de puntos fantasma) o el orden cambiado
 * (el dibujo saltaría entre fotogramas); el que la cumple: cada combinación
 * con su conjunto y orden esperados.
 */
class HeroEffectsTest {

    @Test
    void sinEfectosNoHayIndicadores() {
        assertArrayEquals(new int[0], HeroEffects.of(false, false, false),
                "un héroe sin bonus no lleva puntos");
    }

    @Test
    void cadaEfectoActivoApareceEnElOrdenFijo() {
        assertArrayEquals(new int[] {HeroEffects.BOOSTER},
                HeroEffects.of(false, true, false));
        assertArrayEquals(new int[] {HeroEffects.SUPERCHARGER},
                HeroEffects.of(false, false, true));
        assertArrayEquals(new int[] {HeroEffects.CAMOUFLAGE},
                HeroEffects.of(true, false, false));
        assertArrayEquals(
                new int[] {HeroEffects.BOOSTER, HeroEffects.SUPERCHARGER, HeroEffects.CAMOUFLAGE},
                HeroEffects.of(true, true, true),
                "los tres activos se dibujan en el orden fijo");
        assertArrayEquals(
                new int[] {HeroEffects.BOOSTER, HeroEffects.CAMOUFLAGE},
                HeroEffects.of(true, true, false),
                "sin supercargador el orden se conserva entre los que hay");
    }
}