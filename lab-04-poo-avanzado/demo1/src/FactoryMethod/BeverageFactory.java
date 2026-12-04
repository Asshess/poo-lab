package FactoryMethod;

/**
 * Fábrica abstracta: define el método de creación que cada subclase resuelve.
 * El resto del código pide bebidas sin saber qué clase concreta se instancia.
 */
public abstract class BeverageFactory {

    public abstract Beverage createBeverage();

    public Beverage order() {
        Beverage beverage = createBeverage();
        System.out.println("Preparando " + beverage.name() + " ($" + beverage.price() + ")");
        return beverage;
    }
}
