package ve.ucab.crystalheist.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests de {@link Direction}. */
class DirectionTest {

    @Test
    void hayOchoDirecciones() {
        assertEquals(8, Direction.values().length);
    }

    @Test
    void cardinalesSonLasCuatroDelEnunciado() {
        List<Direction> cardinales = Arrays.stream(Direction.values())
                .filter(Direction::isCardinal)
                .toList();
        assertEquals(4, cardinales.size());
        assertTrue(cardinales.containsAll(
                List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST)));
    }

    @Test
    void diagonalesNoSonCardinales() {
        assertFalse(Direction.NORTH_EAST.isCardinal());
        assertFalse(Direction.SOUTH_WEST.isCardinal());
    }

    @Test
    void componentesSonMinusUnoCeroOUno() {
        for (Direction d : Direction.values()) {
            assertTrue(Math.abs(d.dx()) <= 1 && Math.abs(d.dy()) <= 1);
            assertTrue(d.dx() != 0 || d.dy() != 0, "una dirección no puede ser (0,0)");
        }
    }

    @Test
    void laOpuestaDeLaOpuestaDevuelveAlOriginal() {
        for (Direction d : Direction.values()) {
            assertEquals(d, d.opposite().opposite());
        }
    }

    @Test
    void opuestasDeLasCardinales() {
        assertEquals(Direction.SOUTH, Direction.NORTH.opposite());
        assertEquals(Direction.WEST, Direction.EAST.opposite());
        assertEquals(Direction.NORTH_WEST, Direction.SOUTH_EAST.opposite());
    }
}
