package Adapter;

/** Adapta la impresora antigua a la interfaz nueva sin modificarla. */
public class LegacyPrinterAdapter implements ReceiptPrinter {

    private final LegacyTicketPrinter legacy;

    public LegacyPrinterAdapter(LegacyTicketPrinter legacy) {
        this.legacy = legacy;
    }

    @Override
    public void print(String customer, double total) {
        legacy.printTicket("Cliente: " + customer, total);
    }
}
