package safehome;

public interface Orden {

    void ejecutar();

    void deshacer();

    String getDescripcion();
}