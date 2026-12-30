package ve.ucab.crystalheist.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * Tests de {@link MatchRules} (F4 fase 5, doc 16 §M3): el patrón Strategy que
 * reemplaza la lectura directa de {@link GameConfig}. Cada mutador debe
 * cambiar su valor final y {@link Mutator#NONE} debe reproducir {@link
 * GameConfig} exacto (regla dura de F4: sin mutador el juego es el PDF).
 */
class MatchRulesTest {

    private static final float DELTA = 1e-4f;

    // Equivalencia NONE ≡ GameConfig (caso que la viola: un multiplicador
    // distinto de 1 o un valor absoluto distinto bajo NONE).

    @Test
    void noneReproduceGameConfigExacto() {
        MatchRules reglas = MatchRules.of(Mutator.NONE);
        assertEquals(1f, reglas.speedMul(), DELTA, "NONE no debe alterar la velocidad");
        assertEquals(1f, reglas.weightMul(), DELTA, "NONE no debe alterar el peso");
        assertEquals(1f, reglas.cooldownMul(), DELTA, "NONE no debe alterar los cooldowns");
        assertEquals(GameConfig.CRYSTAL_SPAWN_SECONDS, reglas.crystalSpawnSeconds(), DELTA,
                "NONE debe conservar el periodo de cristales de GameConfig");
        assertEquals(GameConfig.MAX_LOOSE_CRYSTALS, reglas.maxLooseCrystals(),
                "NONE debe conservar el tope de cristales sueltos");
        assertEquals(GameConfig.MATCH_SECONDS, reglas.matchSeconds(),
                "NONE debe conservar la duración de la partida");
        assertEquals(GameConfig.GUARD_VISION_RANGE, reglas.guardVisionRange(), DELTA,
                "NONE debe conservar el alcance de visión de los guardias");
        assertEquals(1f, reglas.glowMul(), DELTA, "NONE no debe alterar el brillo");
        assertEquals(1f, reglas.noiseMul(), DELTA, "NONE no debe alterar el ruido");
    }

    // Cada mutador cambia SU valor final (caso que lo viola: el valor
    // correcto no aparece o aparece en otro mutador).

    @Test
    void apagonBajaElBrilloAlSesentaPorCiento() {
        MatchRules reglas = MatchRules.of(Mutator.APAGON);
        assertEquals(0.6f, reglas.glowMul(), DELTA, "Apagón baja el brillo al 60 %");
        assertEquals(1f, reglas.speedMul(), DELTA, "Apagón no toca la velocidad");
        assertEquals(1f, reglas.noiseMul(), DELTA, "Apagón no toca el ruido");
    }

    @Test
    void frenesiAceleraCristalesYSueltaMasYPantallaCorta() {
        MatchRules reglas = MatchRules.of(Mutator.FRENESI);
        assertEquals(GameConfig.CRYSTAL_SPAWN_SECONDS * 0.5f, reglas.crystalSpawnSeconds(),
                DELTA, "Frenesí: cristales cada la mitad del periodo (3 s)");
        assertEquals(GameConfig.MAX_LOOSE_CRYSTALS * 1.5, reglas.maxLooseCrystals(),
                "Frenesí: 50 % más de cristales sueltos (12)");
        assertEquals(GameConfig.MATCH_SECONDS * 0.75, reglas.matchSeconds(),
                "Frenesí: partida de 6 min (360 s)");
    }

    @Test
    void plomoEndureceElPesoAParteYMedia() {
        MatchRules reglas = MatchRules.of(Mutator.PLOMO);
        assertEquals(1.5f, reglas.weightMul(), DELTA, "Plomo: el peso pesa 50 % más");
        assertEquals(1f, reglas.speedMul(), DELTA, "Plomo no toca la velocidad");
    }

    @Test
    void oidoFineVeLaMitadYoyeElDoble() {
        MatchRules reglas = MatchRules.of(Mutator.OIDO_FINE);
        assertEquals(GameConfig.GUARD_VISION_RANGE * 0.5f, reglas.guardVisionRange(), DELTA,
                "Oído fino: el cono de visión se reduce a la mitad");
        assertEquals(2f, reglas.noiseMul(), DELTA, "Oído fino: el ruido se duplica");
        assertEquals(1f, reglas.glowMul(), DELTA, "Oído fino no toca el brillo");
    }

    @Test
    void turboAceleraVeinteYAcortaCooldownsVeinte() {
        MatchRules reglas = MatchRules.of(Mutator.TURBO);
        assertEquals(1.2f, reglas.speedMul(), DELTA, "Turbo: velocidad base +20 %");
        assertEquals(0.8f, reglas.cooldownMul(), DELTA, "Turbo: cooldowns −20 %");
        assertEquals(1f, reglas.weightMul(), DELTA, "Turbo no toca el peso");
    }

    // Sanidad de la fábrica (caso que la viola: aceptar null).

    @Test
    void ofRechazaMutadorNulo() {
        assertThrows(NullPointerException.class, () -> MatchRules.of(null));
    }
}