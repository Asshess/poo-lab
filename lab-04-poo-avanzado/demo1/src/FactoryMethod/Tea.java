package FactoryMethod;

public class Tea implements Beverage {
    @Override
    public String name() {
        return "Té";
    }

    @Override
    public double price() {
        return 1.75;
    }
}
