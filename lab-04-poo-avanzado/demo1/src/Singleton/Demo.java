package Singleton;

public class Demo {
    public static void run() {
        System.out.println("=== Singleton ===");

        Singleton first = Singleton.getInstance();
        Singleton second = Singleton.getInstance();

        first.increment();
        second.increment();

        System.out.println("first  = " + first);
        System.out.println("second = " + second);
        System.out.println("Misma instancia (first == second): " + (first == second));
        System.out.println("Contador compartido: " + first.getCounter());
        System.out.println();
    }

    public static void main(String[] args) {
        run();
    }
}
