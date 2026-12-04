package FactoryMethod;

public class Espresso implements Beverage {
    @Override
    public String name() {
        return "Espresso";
    }

    @Override
    public double price() {
        return 2.00;
    }
}
