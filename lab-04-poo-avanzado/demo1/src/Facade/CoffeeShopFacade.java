package Facade;

/**
 * Fachada: una sola llamada ordena inventario, cobro y preparación.
 * El cliente no conoce ni coordina los subsistemas internos.
 */
public class CoffeeShopFacade {

    private final Inventory inventory = new Inventory();
    private final Barista barista = new Barista();
    private final CashRegister cashRegister = new CashRegister();

    public void order(String customer, String beverage, double price) {
        if (!inventory.has("café")) {
            System.out.println("No hay café: pedido de " + customer + " cancelado");
            return;
        }

        cashRegister.charge(customer, price);
        inventory.use("café");
        barista.prepare(beverage);
        System.out.println("Pedido de " + customer + " listo");
    }
}
