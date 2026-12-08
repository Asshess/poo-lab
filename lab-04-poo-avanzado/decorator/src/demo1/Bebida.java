package demo1;

/** Bebida base del patrón Decorator: describe y calcula su costo. */
public abstract class Bebida {

    protected String descripcion = "Bebida desconocida";

    public String getDescripcion() {
        return descripcion;
    }

    public abstract double costo();
}
