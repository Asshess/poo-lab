package Decorator;

public class Demo {
    public static void run() {
        System.out.println("=== Decorator ===");

        Coffee coffee = new Espresso();
        coffee = new Milk(coffee);
        coffee = new Sugar(coffee);

        Coffee fancy = new Milk(new Milk(new Espresso()));

        System.out.println(coffee.description() + " = $" + coffee.cost());
        System.out.println(fancy.description() + " = $" + fancy.cost());
        System.out.println();
    }

    public static void main(String[] args) {
        run();
    }
}
