package Strategy;

public class MobilePayment implements PaymentStrategy {
    @Override
    public void pay(double amount) {
        System.out.println("Pagando $" + amount + " desde el móvil");
    }
}
