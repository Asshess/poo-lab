package demo1.Cafes;

import demo1.Bebida;

/** Café base, sin extras: el que envuelven los decoradores. */
public class CafeSimple extends Bebida {

    public CafeSimple() {
        descripcion = "Café simple";
    }

    @Override
    public double costo() {
        return 1.50;
    }
}
