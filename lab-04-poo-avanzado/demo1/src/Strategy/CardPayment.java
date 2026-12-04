package Strategy;

public class CardPayment implements PaymentStrategy {
    @Override
    public void pay(double amount) {
        System.out.println("Pagando $" + amount + " con tarjeta");
    }
}
