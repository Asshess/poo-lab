package ve.ucab.crystalheist.model;

/**
 * Concepto base de todo objeto del mundo (doc 02, sección 3): se modela y no
 * se instancia. Aporta identidad y posición; el tamaño (bounds) lo define
 * cada subtipo porque depende de su naturaleza.
 */
public abstract class GameObject {

    private final int id;
    private Vec2 position;

    /**
     * @param id identificador único del objeto en la partida
     * @param position posición inicial en unidades de casilla
     */
    protected GameObject(int id, Vec2 position) {
        this.id = id;
        this.position = position;
    }

    /** @return identificador único del objeto en la partida. */
    public int id() {
        return id;
    }

    /** @return posición actual en unidades de casilla. */
    public Vec2 position() {
        return position;
    }

    /**
     * Cambia la posición del objeto. Lo llaman el {@code World} (colisiones,
     * ticks) y las propias entidades dentro de su {@code update}.
     */
    public void setPosition(Vec2 position) {
        this.position = position;
    }

    /**
     * @return el área ocupada por el objeto (para colisiones), centrada en su
     *         posición
     */
    public abstract Rect bounds();
}
