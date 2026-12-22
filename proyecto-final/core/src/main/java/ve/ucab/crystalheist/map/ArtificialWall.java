package ve.ucab.crystalheist.map;

/**
 * Muro artificial colocado por la habilidad del Saboteador: se comporta como
 * un muro indestructible para el movimiento. Inmutable; la expiración de los
 * muros activos la gestiona el {@code World} (F1, fase 2).
 */
public final class ArtificialWall implements Tile {

    /** Instancia única de muro artificial. */
    public static final ArtificialWall INSTANCE = new ArtificialWall();

    private ArtificialWall() {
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
        return 3;
    }
}
