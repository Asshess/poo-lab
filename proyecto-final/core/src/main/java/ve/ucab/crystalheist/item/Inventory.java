package ve.ucab.crystalheist.item;

import java.util.ArrayList;
import java.util.List;

/**
 * Inventario genérico (doc 02 §2): colección ordenada de objetos que porta
 * una entidad. El héroe lleva un {@code Inventory<Crystal>} (RF-11..13): la
 * cantidad determina el peso (velocidad) y el brillo (detección), y al morir
 * se <b>derrama</b> con {@link #drainAll()} (RF-14, fase 2).
 *
 * <p>No hay tope de capacidad: el enunciado no fija uno y la penalización de
 * peso es el freno natural. El orden de {@link #items()} es el de entrada,
 * para que cualquier decisión iterándolo sea determinista (regla de oro
 * 4).</p>
 *
 * @param <T> tipo de los objetos (cristales en F3; bonus en la fase 4)
 */
public final class Inventory<T> {

    private final List<T> items = new ArrayList<>();

    /** @return cuántos objetos porta. */
    public int count() {
        return items.size();
    }

    /** @return true si no porta nada. */
    public boolean isEmpty() {
        return items.isEmpty();
    }

    /** @return copia inmutable del contenido, en orden de entrada. */
    public List<T> items() {
        return List.copyOf(items);
    }

    /**
     * Añade un objeto (lo llama el {@code World} al resolver la recogida).
     *
     * @param item el objeto recogido
     */
    public void add(T item) {
        items.add(item);
    }

    /**
     * Vacía el inventario y devuelve lo que contenía, en orden de entrada
     * (el derrame por muerte reubica cada cristal en el sitio de la muerte).
     *
     * @return los objetos que había, en orden
     */
    public List<T> drainAll() {
        List<T> out = List.copyOf(items);
        items.clear();
        return out;
    }
}
