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

    /** @return {@code false}: el muro fijo bloquea el paso. */
    @Override
    public boolean isWalkable() {
        return false;
    }

    /** @return {@code false}: no se puede romper con disparos. */
    @Override
    public boolean isDestructible() {
        return false;
    }

    /**
     * El muro fijo ignora el daño: no hay copia ni rotura.
     *
     * @param damage daño recibido (ignorada)
     * @return esta misma instancia (el tile es inmutable)
     */
    @Override
    public Tile onHit(int damage) {
        return this;
    }

    /** @return código de protocolo {@code 1} (muro fijo). */
    @Override
    public byte code() {
        return 1;
    }
}
