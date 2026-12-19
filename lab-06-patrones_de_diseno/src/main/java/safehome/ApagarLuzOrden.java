package safehome;

public class ApagarLuzOrden implements Orden {

    private final Luz luz;
    private boolean estadoAnterior;
    private boolean ejecutada;

    public ApagarLuzOrden(Luz luz) {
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
        luz.apagar();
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
        return "Apagar luz " + luz.getId();
    }
}
