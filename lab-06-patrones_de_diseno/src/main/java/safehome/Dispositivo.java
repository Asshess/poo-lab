package safehome;

/**
 * Base de los dispositivos controlados (receptores del patrón Command).
 * Notifica automáticamente al CerebroHogar cuando cambia su estado.
 */
public abstract class Dispositivo {

    private final String id;
    private final CerebroHogar cerebro;

    protected Dispositivo(String id, CerebroHogar cerebro) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("El identificador del dispositivo es obligatorio");
        }
        if (cerebro == null) {
            throw new IllegalArgumentException("El dispositivo necesita el CerebroHogar");
        }
        this.id = id;
        this.cerebro = cerebro;
    }

    public String getId() {
        return id;
    }

    protected void notificarCambio(String estado) {
        cerebro.notificarCambio("Dispositivo " + id + " -> " + estado);
    }
}
