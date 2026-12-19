package safehome;

public abstract class Dispositivo {

    private final String id;
    private final CerebroHogar cerebro;

    protected Dispositivo(String id, CerebroHogar cerebro) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("el identificador del dispositivo es obligatorio");
        }
        if (cerebro == null) {
            throw new IllegalArgumentException("el dispositivo necesita el cerebro");
        }
        this.id = id;
        this.cerebro = cerebro;
    }

    public String getId() {
        return id;
    }

    protected void notificarCambio(String estado) {
        cerebro.notificarCambio("dispositivo " + id + " -> " + estado);
    }
}