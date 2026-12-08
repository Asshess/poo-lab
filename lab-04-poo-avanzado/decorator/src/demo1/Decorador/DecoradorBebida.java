package demo1.Decorador;

import demo1.Bebida;

/**
 * Base de todos los decoradores: envuelve otra bebida y delega en ella.
 * Las subclases añaden su descripción y su costo.
 */
public abstract class DecoradorBebida extends Bebida {

    protected final Bebida bebida;

    protected DecoradorBebida(Bebida bebida) {
        this.bebida = bebida;
    }
}
