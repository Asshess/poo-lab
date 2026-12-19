package safehome;

public class AjustarTermostatoOrden implements Orden {

    private final Termostato termostato;
    private final int temperaturaObjetivo;
    private int temperaturaAnterior;
    private boolean ejecutada;

    public AjustarTermostatoOrden(Termostato termostato, int temperaturaObjetivo) {
        if (termostato == null) {
            throw new IllegalArgumentException("el termostato es obligatorio");
        }
        this.termostato = termostato;
        this.temperaturaObjetivo = temperaturaObjetivo;
    }

    @Override
    public void ejecutar() {
        if (ejecutada) {
            throw new IllegalStateException("la orden ya fue ejecutada");
        }
        temperaturaAnterior = termostato.getTemperatura();
        termostato.ajustarTemperatura(temperaturaObjetivo);
        ejecutada = true;
    }

    @Override
    public void deshacer() {
        if (!ejecutada) {
            throw new IllegalStateException("la orden no ha sido ejecutada");
        }
        termostato.ajustarTemperatura(temperaturaAnterior);
        ejecutada = false;
    }

    @Override
    public String getDescripcion() {
        return "ajustar termostato " + termostato.getId() + " a " + temperaturaObjetivo + " c";
    }
}