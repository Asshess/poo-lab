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

    /** @return {@code false}: el muro artificial bloquea el paso. */
    @Override
    public boolean isWalkable() {
        return false;
    }

    /** @return {@code false}: no se rompe con disparos; solo el {@code World} lo retira al expirar. */
    @Override
    public boolean isDestructible() {
        return false;
    }

    /**
     * El muro artificial ignora el daño: no hay copia ni rotura.
     *
     * @param damage daño recibido (ignorada)
     * @return esta misma instancia (el tile es inmutable)
     */
    @Override
    public Tile onHit(int damage) {
        return this;
    }

    /** @return código de protocolo {@code 3} (muro artificial, V9). */
    @Override
    public byte code() {
        return 3;
    }
}
