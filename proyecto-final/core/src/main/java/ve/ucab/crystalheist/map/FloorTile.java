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

    @Override
    public boolean isWalkable() {
        return true;
    }

    @Override
    public boolean isDestructible() {
        return false;
    }

    @Override
    public Tile onHit(int damage) {
        return this;
    }

    @Override
    public byte code() {
        return 0;
    }
}
