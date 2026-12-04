package Strategy;

/** Cada forma de pago es una estrategia intercambiable. */
public interface PaymentStrategy {
    void pay(double amount);
}
