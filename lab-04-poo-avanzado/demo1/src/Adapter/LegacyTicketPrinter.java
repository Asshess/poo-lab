package Adapter;

/**
 * Sistema antiguo que ya funciona y no queremos tocar: imprime con su propio
 * formato y su propia firma de método.
 */
public class LegacyTicketPrinter {

    public void printTicket(String text, double amount) {
        System.out.println("[TICKET ANTIGUO] " + text + " --- total: $" + amount);
    }
}
