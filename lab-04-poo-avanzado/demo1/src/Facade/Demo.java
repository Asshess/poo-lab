package Facade;

public class Demo {
    public static void run() {
        System.out.println("=== Facade ===");

        CoffeeShopFacade shop = new CoffeeShopFacade();
        shop.order("Ana", "Latte", 3.25);
        shop.order("Luis", "Espresso", 2.00);
        System.out.println();
    }

    public static void main(String[] args) {
        run();
    }
}
