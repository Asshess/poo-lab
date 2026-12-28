package ve.ucab.crystalheist.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    /**
     * F4 fase 5 (V6): la máscara de 9 bits que viaja en el protocolo
     * sobrevive el ida y vuelta {@code fromMask(mask())} — cada flag en su
     * bit del orden M1-M9 del doc 16 §2.
     */
    @Test
    void mascaraIdaYVuelta() {
        for (Features f : new Features[]{
                Features.NONE, Features.DEFAULT,
                new Features(true, false, false, false, false, false, false, false, false),
                new Features(false, true, false, false, false, false, false, false, false),
                new Features(false, false, true, false, false, false, false, false, false),
                new Features(false, false, false, true, false, false, false, false, false),
                new Features(false, false, false, false, true, false, false, false, false),
                new Features(false, false, false, false, false, true, false, false, false),
                new Features(false, false, false, false, false, false, true, false, false),
                new Features(false, false, false, false, false, false, false, true, false),
                new Features(false, false, false, false, false, false, false, false, true),
                new Features(true, true, true, true, true, true, true, true, true)}) {
            assertEquals(f, Features.fromMask(f.mask()),
                    "fromMask(mask()) debe devolver el mismo Features: " + f);
        }
        // El orden de los bits es el del doc: bit 0 = M1 ruido … bit 8 = M9
        // esquiva. Un bit fuera de orden rompería el panel del cliente.
        assertEquals(1, new Features(true, false, false, false, false, false, false, false, false).mask());
        assertEquals(1 << 8, new Features(false, false, false, false, false, false, false, false, true).mask());
    }

    /**
     * F4 fase 5 (V6): {@code fromMask} ignora los bits por encima de bit 8 —
     * un emisor nuevo que añada flags no rompe a los receptores viejos.
     */
    @Test
    void fromMaskIgnoraBitsAltos() {
        assertEquals(Features.NONE,
                Features.fromMask(Features.NONE.mask() | (1 << 9) | (1 << 15)));
        assertEquals(Features.DEFAULT,
                Features.fromMask(Features.DEFAULT.mask() | (1 << 9)));
    }
}