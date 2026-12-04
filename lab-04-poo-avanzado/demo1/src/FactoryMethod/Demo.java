package FactoryMethod;

public class Demo {
    public static void run() {
        System.out.println("=== Factory Method ===");

        BeverageFactory coffeeFactory = new CoffeeFactory();
        BeverageFactory teaFactory = new TeaFactory();

        coffeeFactory.order();
        teaFactory.order();
        System.out.println();
    }

    public static void main(String[] args) {
        run();
    }
}
