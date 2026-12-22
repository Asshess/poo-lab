package ve.ucab.crystalheist.map;

/**
 * Muro indestructible del mapa: no se puede pisar ni romper. Objeto de valor
 * inmutable con instancia única.
 */
public final class IndestructibleWall implements Tile {

    /** Instancia única de muro fijo. */
    public static final IndestructibleWall INSTANCE = new IndestructibleWall();

    private IndestructibleWall() {
    }

    @Override
    public boolean isWalkable() {
        return false;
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
        return 1;
    }
}
