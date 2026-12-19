package safehome;

public class DesbloquearPuertaOrden implements Orden {

    private final Cerradura cerradura;
    private boolean estadoAnterior;
    private boolean ejecutada;

    public DesbloquearPuertaOrden(Cerradura cerradura) {
        if (cerradura == null) {
            throw new IllegalArgumentException("La cerradura es obligatoria");
        }
        this.cerradura = cerradura;
    }

    @Override
    public void ejecutar() {
        if (ejecutada) {
            throw new IllegalStateException("La orden ya fue ejecutada");
        }
        estadoAnterior = cerradura.isBloqueada();
        cerradura.desbloquear();
        ejecutada = true;
    }

    @Override
    public void deshacer() {
        if (!ejecutada) {
            throw new IllegalStateException("La orden no ha sido ejecutada");
        }
        cerradura.establecerBloqueada(estadoAnterior);
        ejecutada = false;
    }

    @Override
    public String getDescripcion() {
        return "Desbloquear puerta " + cerradura.getId();
    }
}
