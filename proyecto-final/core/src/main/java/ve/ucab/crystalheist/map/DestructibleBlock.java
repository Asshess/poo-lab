package ve.ucab.crystalheist.map;

/**
 * Bloque destructible: obstáculo que se rompe al acumular
 * {@link #hp()} puntos de daño y deja su casilla como piso. Inmutable: cada
 * impacto produce una copia con el HP reducido (o un {@link FloorTile} al
 * romperse), nunca muta el tile de la retícula.
 */
public final class DestructibleBlock implements Tile {

    private final int hp;

    /**
     * @param hp puntos de vida del bloque (&ge; 1)
     */
    public DestructibleBlock(int hp) {
        if (hp < 1) {
            throw new IllegalArgumentException("el bloque necesita al menos 1 de HP: " + hp);
        }
        this.hp = hp;
    }

    /** @return HP restante del bloque. */
    public int hp() {
        return hp;
    }

    @Override
    public boolean isWalkable() {
        return false;
    }

    @Override
    public boolean isDestructible() {
        return true;
    }

    @Override
    public Tile onHit(int damage) {
        int restante = hp - damage;
        return restante <= 0 ? FloorTile.INSTANCE : new DestructibleBlock(restante);
    }

    @Override
    public byte code() {
        return 2;
    }
}
