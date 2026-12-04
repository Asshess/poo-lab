package Decorator;

/** Envuelve un café y delega en él; las subclases añaden comportamiento. */
public abstract class CoffeeDecorator implements Coffee {

    protected final Coffee inner;

    protected CoffeeDecorator(Coffee inner) {
        this.inner = inner;
    }
}
