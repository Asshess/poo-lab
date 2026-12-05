package ve.ucab.crystalheist.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Tests de {@link GameConfig}: fórmulas y sanidad de las constantes. */
class GameConfigTest {

    @Test
    void diezCristalesDejanLaVelocidadAlCuarentaPorCiento() {
        assertEquals(4.0f * 0.4f, GameConfig.effectiveSpeed(4.0f, 10), 1e-4f);
    }

    @Test
    void sinCristalesLaVelocidadEsLaBase() {
        assertEquals(4.5f, GameConfig.effectiveSpeed(4.5f, 0), 1e-4f);
    }

    @Test
    void laVelocidadSiempreDisminuyeConElBotin() {
        for (int n = 0; n < GameConfig.CRYSTALS_TO_WIN; n++) {
            assertTrue(GameConfig.effectiveSpeed(4f, n + 1) < GameConfig.effectiveSpeed(4f, n));
        }
    }

    @Test
    void brilloYDeteccionCrecenConElBotin() {
        assertEquals(GameConfig.GLOW_BASE, GameConfig.glowRadius(0), 1e-4f);
        assertEquals(1.5f + 10 * 0.35f, GameConfig.glowRadius(10), 1e-4f);
        assertEquals(GameConfig.DETECT_BASE, GameConfig.detectRadius(0), 1e-4f);
        assertEquals(4.0f + 10 * 0.5f, GameConfig.detectRadius(10), 1e-4f);
    }

    @Test
    void lasConstantesBasicasTienenSentido() {
        assertTrue(GameConfig.TILE_SIZE > 0);
        assertTrue(GameConfig.TICK_RATE > 0);
        assertTrue(GameConfig.SNAPSHOT_RATE <= GameConfig.TICK_RATE);
        assertEquals(480, GameConfig.MATCH_SECONDS);
        assertEquals(10, GameConfig.CRYSTALS_TO_WIN);
        // Respawn e invulnerabilidad son parámetros distintos (ver decisiones.md)
        assertTrue(GameConfig.RESPAWN_SECONDS > GameConfig.SPAWN_INVULNERABLE_SECONDS);
    }
}
