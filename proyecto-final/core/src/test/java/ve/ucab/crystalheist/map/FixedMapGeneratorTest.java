package ve.ucab.crystalheist.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tarea 2.18 (plan 14 §9): el mapa de respaldo ({@link FixedMapGenerator} →
 * {@code vault01}) también pasa todas las reglas y queda marcado como
 * respaldo. Cubre el punto (f) de los tests de la fase 4.
 */
class FixedMapGeneratorTest {

    @Test
    void fixedMapGeneratorDevuelveVault01MarcadoComoRespaldo() {
        GeneratedMap generated = new FixedMapGenerator().generate(42L, MapStyle.ABIERTO);
        assertTrue(generated.fallback(), "el mapa de respaldo debe quedar marcado como fallback");
        assertEquals(0, generated.attempts(), "el respaldo no consume intentos");
        assertEquals(42L, generated.seed());
        assertEquals(MapStyle.ABIERTO, generated.style());
        assertEquals(31, generated.map().width());
        assertEquals(19, generated.map().height());
        assertEquals(48, generated.map().crateCount());
    }

    @Test
    void elMapaDeRespaldoPasaTodasLasReglas() throws Exception {
        GeneratedMap generated = new FixedMapGenerator().generate(7L, MapStyle.LABERINTO);
        List<Violation> violations = MapValidator.standard().validate(generated.map());
        assertTrue(violations.isEmpty(),
                "FixedMapGenerator (vault01) debe cumplir R1–R8; falla: " + violations);
    }

    @Test
    void elValidadorEstandarTieneLasOchoReglasEnOrden() {
        List<String> ids = MapValidator.standard().rules().stream().map(MapRule::id).toList();
        assertEquals(List.of("R1", "R2", "R3", "R4", "R5", "R6", "R7", "R8"), ids);
    }
}
