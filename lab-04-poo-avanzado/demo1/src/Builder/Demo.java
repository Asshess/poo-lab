package Builder;

public class Demo {
    public static void run() {
        System.out.println("=== Builder ===");

        Order first = new Order.Builder("Ana", "Latte")
                .size("grande")
                .extraShot()
                .takeaway()
                .build();

        Order second = new Order.Builder("Luis", "Té")
                .build();

        System.out.println(first);
        System.out.println(second);
        System.out.println();
    }

    public static void main(String[] args) {
        run();
    }
}
