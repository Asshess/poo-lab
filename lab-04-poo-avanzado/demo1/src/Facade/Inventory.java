package Facade;

import java.util.HashMap;
import java.util.Map;

/** Subsistema interno de inventario. */
public class Inventory {

    private final Map<String, Integer> stock = new HashMap<>();

    public Inventory() {
        stock.put("café", 10);
        stock.put("leche", 10);
    }

    public boolean has(String item) {
        return stock.getOrDefault(item, 0) > 0;
    }

    public void use(String item) {
        stock.put(item, stock.get(item) - 1);
    }
}
