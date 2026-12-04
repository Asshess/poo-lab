package Decorator;

public class Milk extends CoffeeDecorator {

    public Milk(Coffee inner) {
        super(inner);
    }

    @Override
    public String description() {
        return inner.description() + " + leche";
    }

    @Override
    public double cost() {
        return inner.cost() + 0.50;
    }
}
