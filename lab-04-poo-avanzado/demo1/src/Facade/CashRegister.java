package Facade;

/** Subsistema interno de cobro. */
public class CashRegister {

    public void charge(String customer, double amount) {
        System.out.println("Caja: cobro de $" + amount + " a " + customer);
    }
}
