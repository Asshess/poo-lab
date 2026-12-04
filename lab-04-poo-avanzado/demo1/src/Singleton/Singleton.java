package Singleton;

/**
 * Ejemplo del patrón Singleton: una sola instancia compartida en toda la
 * aplicación, creada de forma perezosa (solo cuando se pide por primera vez).
 */
public class Singleton {

    /** Única instancia de la clase. */
    private static Singleton instance;

    /** Estado compartido por todos los que usan la instancia. */
    private int counter;

    /** Constructor privado: nadie de fuera puede hacer new Singleton(). */
    private Singleton() {
    }

    /**
     * Devuelve siempre la misma instancia.
     * synchronized evita que dos hilos creen dos objetos a la vez.
     */
    public static synchronized Singleton getInstance() {
        if (instance == null) {
            instance = new Singleton();
        }
        return instance;
    }

    public void increment() {
        counter++;
    }

    public int getCounter() {
        return counter;
    }
}
