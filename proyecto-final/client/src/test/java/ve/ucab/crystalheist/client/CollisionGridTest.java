package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.map.DestructibleBlock;
import ve.ucab.crystalheist.map.FloorTile;
import ve.ucab.crystalheist.map.IndestructibleWall;
import ve.ucab.crystalheist.map.Tile;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.net.MapStyle;
import ve.ucab.crystalheist.net.MatchStart;

/**
 * Tests de la {@link CollisionGrid}: reconstrucción de la retícula desde
 * el {@link MatchStart} (byte a byte, fila a fila) y colisión por eje
 * espejo del {@code World} del servidor (mismo EPS, misma resolución
 * X→Y, mismo HERO_SIZE).
 */
class CollisionGridTest {

    private static CollisionGrid piso(int cols, int rows) {
        Tile[][] grid = new Tile[rows][cols];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                grid[r][c] = FloorTile.INSTANCE;
            }
        }
        return new CollisionGrid(cols, rows, grid);
    }

    @Test
    void fromMatchStartReconstruyeLaRetriculaFilaAFila() {
        // 4x2: fila 0 = piso, muro, bloque, muro artificial; fila 1 = piso, piso, muro, piso
        byte[] grid = {0, 1, 2, 3, 0, 0, 1, 0};
        MatchStart m = new MatchStart(12345L, MapStyle.LABERINTO, 4, 2, grid,
                new MatchStart.Cell(1, 0), List.of(), List.of(), 1,
                ve.ucab.crystalheist.rules.Features.DEFAULT,
                ve.ucab.crystalheist.rules.Mutator.NONE);
        CollisionGrid c = CollisionGrid.fromMatchStart(m);
        assertEquals(4, c.cols());
        assertEquals(2, c.rows());
        assertTrue(c.tileAt(0, 0) instanceof FloorTile);
        assertTrue(c.tileAt(1, 0) instanceof IndestructibleWall);
        assertTrue(c.tileAt(2, 0) instanceof DestructibleBlock);
        // el código 3 es muro artificial (Tile.fromCode)
        assertFalse(c.isWalkable(3, 0));
        assertTrue(c.tileAt(3, 1) instanceof FloorTile, "la fila 1 empieza en el índice 4");
        assertFalse(c.isWalkable(2, 1));
    }

    @Test
    void fueraDeRangoNoEsPisble() {
        CollisionGrid c = piso(4, 2);
        assertFalse(c.isWalkable(-1, 0));
        assertFalse(c.isWalkable(4, 0));
        assertFalse(c.isWalkable(0, -1));
        assertFalse(c.isWalkable(0, 2));
        assertEquals(null, c.tileAt(9, 9));
    }

    @Test
    void enPisoLibreSeDesplazaCompleto() {
        CollisionGrid c = piso(10, 10);
        Vec2 fin = c.resolveMovement(1f, 1f, new Vec2(0.5f, 0.25f));
        assertEquals(1.5f, fin.x(), 0.001f);
        assertEquals(1.25f, fin.y(), 0.001f);
    }

    @Test
    void contraUnMuroEsteSeAcomodaEnLaCara() {
        // muro en la columna 5
        CollisionGrid c = piso(10, 10);
        for (int r = 0; r < 10; r++) {
            c.setTile(5, r, IndestructibleWall.INSTANCE);
        }
        // pegado a la cara oeste (4.7: el rect llega justo a 5.0): un paso
        // que invada la columna del muro se frena en la cara
        Vec2 fin = c.resolveMovement(4.7f, 1f, new Vec2(0.5f, 0f));
        assertEquals(4.7f, fin.x(), 0.001f,
                "el centro del héroe se detiene a HERO_SIZE/2 de la cara del muro");
        // y desde la cara este (6.3 = 5+1+0.3), de vuelta hacia el muro
        Vec2 finOeste = c.resolveMovement(6.3f, 1f, new Vec2(-0.5f, 0f));
        assertEquals(6.3f, finOeste.x(), 0.001f, "idéntico contra la cara este");
    }

    @Test
    void resuelveXYPorEjeXPrimero() {
        // esquina: muro arriba (fila 2, col 5) y a la derecha (col 5, fila 1);
        // el héroe va en diagonal: X se bloquea, Y se desplaza completo
        CollisionGrid c = piso(10, 10);
        c.setTile(5, 1, IndestructibleWall.INSTANCE);
        c.setTile(5, 2, IndestructibleWall.INSTANCE);
        Vec2 fin = c.resolveMovement(4.9f, 1.1f, new Vec2(0.5f, 0.5f));
        assertEquals(5f - 0.6f / 2f, fin.x(), 0.001f, "X se bloquea contra el muro");
        assertEquals(1.6f, fin.y(), 0.001f, "Y se desplaza completo (su columna es libre)");
    }

    @Test
    void unBloqueRotoPasaAPiso() {
        CollisionGrid c = piso(10, 10);
        c.setTile(5, 3, new DestructibleBlock(3));
        assertFalse(c.isWalkable(5, 3));
        c.setTile(5, 3, FloorTile.INSTANCE);
        assertTrue(c.isWalkable(5, 3), "el GameEventMsg BLOCK_DESTROYED lo vuelve piso");
        Vec2 fin = c.resolveMovement(4.9f, 3f, new Vec2(3f, 0f));
        assertEquals(7.9f, fin.x(), 0.001f, "ya no bloquea el movimiento");
    }

    @Test
    void elBordeExactoDelTileNoCuentaComoColision() {
        // EPS: un rect que llega justo al borde del tile de al lado (sin
        // invadirlo) no debe colisionar (mismo criterio que el World del
        // servidor): destino 4.7 → rect 4.4..5.0 → no pisa la columna 5
        CollisionGrid c = piso(10, 10);
        c.setTile(5, 3, IndestructibleWall.INSTANCE);
        Vec2 fin = c.resolveMovement(4.6f, 3f, new Vec2(0.1f, 0f));
        assertEquals(4.7f, fin.x(), 0.001f, "pegado al borde: sigue avanzando");
    }
}
