package safehome;

public class BloquearPuertaOrden implements Orden {

    private final Cerradura cerradura;
    private boolean estadoAnterior;
    private boolean ejecutada;

    public BloquearPuertaOrden(Cerradura cerradura) {
        if (cerradura == null) {
            throw new IllegalArgumentException("la cerradura es obligatoria");
        }
        this.cerradura = cerradura;
    }

    @Override
    public void ejecutar() {
        if (ejecutada) {
            throw new IllegalStateException("la orden ya fue ejecutada");
        }
        estadoAnterior = cerradura.isBloqueada();
        cerradura.bloquear();
        ejecutada = true;
    }

    @Override
    public void deshacer() {
        if (!ejecutada) {
            throw new IllegalStateException("la orden no ha sido ejecutada");
        }
        cerradura.establecerBloqueada(estadoAnterior);
        ejecutada = false;
    }

    @Override
    public String getDescripcion() {
        return "bloquear puerta " + cerradura.getId();
    }
}