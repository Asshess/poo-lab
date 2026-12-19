package safehome;

/**
 * Patrón Command: cada acción del hogar es un objeto independiente.
 */
public interface Orden {

    void ejecutar();

    void deshacer();

    String getDescripcion();
}
