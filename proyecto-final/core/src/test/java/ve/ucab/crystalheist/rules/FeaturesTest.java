package ve.ucab.crystalheist.rules;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests de {@link Features} (F4 fase 5, doc 16 §2): los interruptores M1-M9.
 * {@link Features#NONE} debe apagar todo (el juego idéntico al PDF, regla dura
 * de F4) y {@link Features#DEFAULT} es la propuesta de compuerta arcade.
 */
class FeaturesTest {

    @Test
    void noneApagaTodasLasMecanicas() {
        Features f = Features.NONE;
        assertFalse(f.noise(), "NONE: M1 ruido apagado");
        assertFalse(f.surge(), "NONE: M2 sobrecarga apagada");
        assertFalse(f.mutators(), "NONE: M3 mutadores apagados");
        assertFalse(f.leaderMark(), "NONE: M4 líder marcado apagado");
        assertFalse(f.bigCrystal(), "NONE: M5 cristal mayor apagado");
        assertFalse(f.barrels(), "NONE: M6 barriles apagados");
        assertFalse(f.guardVariety(), "NONE: M7 guardias con variedad apagados");
        assertFalse(f.awards(), "NONE: M8 premios apagados");
        assertFalse(f.dash(), "NONE: M9 esquiva apagada");
    }

    @Test
    void defaultEnciendeLasPrioridadesUnoACinco() {
        Features f = Features.DEFAULT;
        // Prioridades 1-5 del doc 16 §7 (mutadores, ruido, sobrecarga, líder,
        // premios): encendidas; las 6-9 (cristal mayor, barriles, guardias con
        // variedad, esquiva) quedan para que el playtest las valide.
        assertTrue(f.mutators(), "DEFAULT: M3 mutadores encendido (prioridad 1)");
        assertTrue(f.noise(), "DEFAULT: M1 ruido encendido (prioridad 2)");
        assertTrue(f.surge(), "DEFAULT: M2 sobrecarga encendida (prioridad 3)");
        assertTrue(f.leaderMark(), "DEFAULT: M4 líder marcado encendido (prioridad 4)");
        assertTrue(f.awards(), "DEFAULT: M8 premios encendido (prioridad 5)");
        assertFalse(f.bigCrystal(), "DEFAULT: M5 cristal mayor apagado (prioridad 6)");
        assertFalse(f.barrels(), "DEFAULT: M6 barriles apagados (prioridad 7)");
        assertFalse(f.dash(), "DEFAULT: M9 esquiva apagada (prioridad 8)");
        assertFalse(f.guardVariety(), "DEFAULT: M7 guardias con variedad apagados (prioridad 9)");
    }
}