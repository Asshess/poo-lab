package demo1.Cafes;

import demo1.Bebida;
import demo1.Decorador.DecoradorBebida;

/** TODO: copia el patrón de ConLeche y cambia el texto y el precio. */
public class ConChocolate extends DecoradorBebida {

    public ConChocolate(Bebida bebida) {
        super(bebida);
    }

    @Override
    public String getDescripcion() {
        // TODO: devuelve la descripción de la bebida envuelta + " + chocolate"
        return bebida.getDescripcion();
    }

    @Override
    public double costo() {
        // TODO: suma el precio del chocolate al costo de la bebida envuelta
        return bebida.costo();
    }
}
