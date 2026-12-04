package Strategy;

public class Demo {
    public static void run() {
        System.out.println("=== Strategy ===");

        Checkout checkout = new Checkout(new CardPayment());
        checkout.pay(3.25);

        checkout.setStrategy(new CashPayment());
        checkout.pay(2.00);

        checkout.setStrategy(new MobilePayment());
        checkout.pay(1.75);
        System.out.println();
    }

    public static void main(String[] args) {
        run();
    }
}
