package safehome;

public class EncenderLuzOrden implements Orden {

    private final Luz luz;
    private boolean estadoAnterior;
    private boolean ejecutada;

    public EncenderLuzOrden(Luz luz) {
        if (luz == null) {
            throw new IllegalArgumentException("La luz es obligatoria");
        }
        this.luz = luz;
    }

    @Override
    public void ejecutar() {
        if (ejecutada) {
            throw new IllegalStateException("La orden ya fue ejecutada");
        }
        estadoAnterior = luz.isEncendida();
        luz.encender();
        ejecutada = true;
    }

    @Override
    public void deshacer() {
        if (!ejecutada) {
            throw new IllegalStateException("La orden no ha sido ejecutada");
        }
        luz.establecerEstado(estadoAnterior);
        ejecutada = false;
    }

    @Override
    public String getDescripcion() {
        return "Encender luz " + luz.getId();
    }
}
