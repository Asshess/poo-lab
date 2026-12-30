package ve.ucab.crystalheist.map;

/**
 * Piso: casilla pisible e indestructible. Objeto de valor inmutable; todas
 * las casillas de piso son la misma instancia (como {@code Vec2.ZERO}).
 */
public final class FloorTile implements Tile {

    /** Instancia única de piso. */
    public static final FloorTile INSTANCE = new FloorTile();

    private FloorTile() {
    }

    /** @return {@code true}: el piso es transitable. */
    @Override
    public boolean isWalkable() {
        return true;
    }

    /** @return {@code false}: el piso no se rompe. */
    @Override
    public boolean isDestructible() {
        return false;
    }

    /**
     * El piso ignora el daño: no hay copia ni rotura.
     *
     * @param damage daño recibido (ignorada)
     * @return esta misma instancia (el tile es inmutable)
     */
    @Override
    public Tile onHit(int damage) {
        return this;
    }

    /** @return código de protocolo {@code 0} (piso). */
    @Override
    public byte code() {
        return 0;
    }
}
