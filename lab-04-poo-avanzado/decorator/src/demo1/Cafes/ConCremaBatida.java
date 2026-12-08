package demo1.Cafes;

import demo1.Bebida;
import demo1.Decorador.DecoradorBebida;

/** TODO: copia el patrón de ConLeche y cambia el texto y el precio. */
public class ConCremaBatida extends DecoradorBebida {

    public ConCremaBatida(Bebida bebida) {
        super(bebida);
    }

    @Override
    public String getDescripcion() {
        // TODO: devuelve la descripción de la bebida envuelta + " + crema batida"
        return bebida.getDescripcion();
    }

    @Override
    public double costo() {
        // TODO: suma el precio de la crema batida al costo de la bebida envuelta
        return bebida.costo();
    }
}
