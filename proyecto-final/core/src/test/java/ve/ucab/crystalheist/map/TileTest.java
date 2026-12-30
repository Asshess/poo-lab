package ve.ucab.crystalheist.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests de la jerarquía de tiles: el comportamiento de {@link Tile#onHit}
 * (caso que rompe y caso que no) y las propiedades de pisodez/ruptura de
 * cada subtipo.
 */
class TileTest {

    // Caso que cumple: el daño parcial deja el bloque con el HP reducido.

    @Test
    void unImpactoParcialReduceElHpYDejaBloque() {
        DestructibleBlock bloque = new DestructibleBlock(GameConfig.CRATE_HP);
        Tile siguiente = bloque.onHit(1);
        assertTrue(siguiente instanceof DestructibleBlock,
                "un impacto de 1 no debería romper un bloque de " + GameConfig.CRATE_HP);
        assertEquals(GameConfig.CRATE_HP - 1, ((DestructibleBlock) siguiente).hp());
    }

    // Caso que viola la expectativa contraria: el daño suficiente lo destruye.

    @Test
    void unImpactoSuficienteRompeElBloqueYDejaPiso() {
        DestructibleBlock bloque = new DestructibleBlock(2);
        Tile siguiente = bloque.onHit(2);
        assertTrue(siguiente instanceof FloorTile,
                "el daño igual al HP debe convertir el bloque en piso");
        assertTrue(siguiente.isWalkable(), "la casilla rota debe quedar pisable");
    }

    @Test
    void unDañoExcesivoTambienRompeElBloque() {
        Tile siguiente = new DestructibleBlock(1).onHit(10);
        assertTrue(siguiente instanceof FloorTile);
    }

    @Test
    void losIndestructiblesDevuelvenLaMismaInstancia() {
        assertSame(IndestructibleWall.INSTANCE, IndestructibleWall.INSTANCE.onHit(99));
        assertSame(ArtificialWall.INSTANCE, ArtificialWall.INSTANCE.onHit(99));
        assertSame(FloorTile.INSTANCE, FloorTile.INSTANCE.onHit(99));
    }

    @Test
    void lasPropiedadesDePisabilidadYRupturaSonCorrectas() {
        assertTrue(FloorTile.INSTANCE.isWalkable());
        assertFalse(FloorTile.INSTANCE.isDestructible());
        assertFalse(IndestructibleWall.INSTANCE.isWalkable());
        assertFalse(IndestructibleWall.INSTANCE.isDestructible());
        assertFalse(ArtificialWall.INSTANCE.isWalkable());
        assertFalse(ArtificialWall.INSTANCE.isDestructible());
        assertFalse(new DestructibleBlock(1).isWalkable());
        assertTrue(new DestructibleBlock(1).isDestructible());
    }

    @Test
    void unBloqueConHpCeroNoEsValido() {
        assertThrows(IllegalArgumentException.class, () -> new DestructibleBlock(0));
    }

    // fromChar: los caracteres de casilla vs. los marcadores de posición.

    @Test
    void fromCharTraduceLosSimbolosDelFormato() {
        assertTrue(Tile.fromChar('#') instanceof IndestructibleWall);
        assertTrue(Tile.fromChar('.') instanceof FloorTile);
        assertTrue(Tile.fromChar('+') instanceof DestructibleBlock);
        assertEquals(GameConfig.CRATE_HP,
                ((DestructibleBlock) Tile.fromChar('+')).hp(),
                "el loader debe crear los bloques con el HP de GameConfig");
        // Barril explosivo (F4 M6, doc 16 §M6): es un tile, no un marcador.
        assertTrue(Tile.fromChar('B') instanceof ExplosiveBarrel);
        assertEquals(GameConfig.BARREL_HP,
                ((ExplosiveBarrel) Tile.fromChar('B')).hp(),
                "el loader debe crear los barriles con el HP de GameConfig");
        // Marcadores de posición (no son tiles)
        for (char c : "C123abcGK".toCharArray()) {
            org.junit.jupiter.api.Assertions.assertNull(Tile.fromChar(c),
                    "'" + c + "' es un marcador de posición, no un tile");
        }
    }

    // code()/fromCode: la cuadrícula viaja en MatchStart un byte por casilla.

    @Test
    void losCodigosDeProtocoloSonDistintosYEstables() {
        assertEquals(0, FloorTile.INSTANCE.code());
        assertEquals(1, IndestructibleWall.INSTANCE.code());
        assertEquals(2, new DestructibleBlock(GameConfig.CRATE_HP).code());
        assertEquals(3, ArtificialWall.INSTANCE.code());
        // Código 4 reservado al barril explosivo desde F4 M6 (V9).
        assertEquals(4, new ExplosiveBarrel(GameConfig.BARREL_HP).code());
    }

    // Caso que cumple: fromCode reconstruye el mismo subtipo.

    @Test
    void fromCodeReconstruyeElMismoSubtipo() {
        for (byte c = 0; c <= 4; c++) {
            Tile tile = Tile.fromCode(c);
            assertEquals(c, tile.code(), "code() y fromCode() deben ser inversos para " + c);
        }
        assertTrue(Tile.fromCode((byte) 0) instanceof FloorTile);
        assertTrue(Tile.fromCode((byte) 1) instanceof IndestructibleWall);
        assertTrue(Tile.fromCode((byte) 2) instanceof DestructibleBlock);
        assertTrue(Tile.fromCode((byte) 3) instanceof ArtificialWall);
        assertTrue(Tile.fromCode((byte) 4) instanceof ExplosiveBarrel);
        // El bloque reconstruido sale con su HP completo.
        assertEquals(GameConfig.CRATE_HP, ((DestructibleBlock) Tile.fromCode((byte) 2)).hp());
        assertEquals(GameConfig.BARREL_HP, ((ExplosiveBarrel) Tile.fromCode((byte) 4)).hp());
    }

    // Caso que viola: un código fuera de rango no existe.

    @Test
    void fromCodeRechazaUnCodigoInexistente() {
        assertThrows(IllegalArgumentException.class, () -> Tile.fromCode((byte) 5));
        assertThrows(IllegalArgumentException.class, () -> Tile.fromCode((byte) -1));
    }
}
