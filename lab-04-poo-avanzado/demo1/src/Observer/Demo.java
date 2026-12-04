package Observer;

public class Demo {
    public static void run() {
        System.out.println("=== Observer ===");

        Order order = new Order();
        order.addObserver(new Customer("Ana"));
        order.addObserver(new KitchenDisplay());

        order.setStatus("En preparación");
        order.setStatus("Listo para retirar");
        System.out.println();
    }

    public static void main(String[] args) {
        run();
    }
}
