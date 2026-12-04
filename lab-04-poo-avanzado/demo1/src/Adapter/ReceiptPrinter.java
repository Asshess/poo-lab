package Adapter;

/** Interfaz que usa el código nuevo de la cafetería. */
public interface ReceiptPrinter {
    void print(String customer, double total);
}
