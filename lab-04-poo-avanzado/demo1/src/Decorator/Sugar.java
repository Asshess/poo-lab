package Decorator;

public class Sugar extends CoffeeDecorator {

    public Sugar(Coffee inner) {
        super(inner);
    }

    @Override
    public String description() {
        return inner.description() + " + azúcar";
    }

    @Override
    public double cost() {
        return inner.cost() + 0.25;
    }
}
