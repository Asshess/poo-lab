package ve.ucab.crystalheist.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests de {@link Inventory} (doc 02 §2): colección ordenada, sin tope, con
 * drenaje en orden de entrada (el derrame por muerte lo reubica después).
 */
class InventoryTest {

    @Test
    void empiezaVacio() {
        Inventory<String> inventario = new Inventory<>();
        assertEquals(0, inventario.count());
        assertTrue(inventario.isEmpty());
        assertTrue(inventario.items().isEmpty());
    }

    @Test
    void añadeYCuentaEnOrdenDeEntrada() {
        Inventory<String> inventario = new Inventory<>();
        inventario.add("a");
        inventario.add("b");
        inventario.add("c");
        assertEquals(3, inventario.count());
        assertEquals(List.of("a", "b", "c"), inventario.items(),
                "el inventario debe conservar el orden de entrada (determinismo)");
    }

    @Test
    void drainAllDevuelveTodoYLoDejaVacio() {
        Inventory<String> inventario = new Inventory<>();
        inventario.add("a");
        inventario.add("b");
        List<String> derrame = inventario.drainAll();
        assertEquals(List.of("a", "b"), derrame,
                "el derrame debe devolver los objetos en orden de entrada");
        assertEquals(0, inventario.count());
        assertTrue(inventario.isEmpty());
    }

    @Test
    void itemsDevuelveUnaCopiaInmutable() {
        Inventory<String> inventario = new Inventory<>();
        inventario.add("a");
        List<String> vista = inventario.items();
        inventario.add("b");
        assertEquals(1, vista.size(),
                "la vista devuelta no debe cambiar cuando el inventario crece");
    }
}
