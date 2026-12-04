package Adapter;

public class Demo {
    public static void run() {
        System.out.println("=== Adapter ===");

        ReceiptPrinter printer = new LegacyPrinterAdapter(new LegacyTicketPrinter());
        printer.print("Ana", 3.25);
        System.out.println();
    }

    public static void main(String[] args) {
        run();
    }
}
