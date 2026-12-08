package demo1.Cafes;

import demo1.Bebida;
import demo1.Decorador.DecoradorBebida;

/** Ejemplo resuelto: la leche añade 0.30 al costo. */
public class ConLeche extends DecoradorBebida {

    public ConLeche(Bebida bebida) {
        super(bebida);
    }

    @Override
    public String getDescripcion() {
        return bebida.getDescripcion() + " + leche";
    }

    @Override
    public double costo() {
        return bebida.costo() + 0.30;
    }
}
