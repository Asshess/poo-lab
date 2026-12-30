package ve.ucab.crystalheist.map;

import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Barril explosivo (F4 M6, doc 16 §M6): un bloque más de la retícula
 * (cuenta como bloque para caminos y validación —no pisable, destructible—)
 * que <b>detona al romperse</b>: {@value GameConfig#BARREL_DAMAGE} de daño
 * en radio {@value GameConfig#BARREL_RADIUS} a todos los vivos del radio
 * (incluido quien lo rompió), rompe los bloques vecinos —otros barriles
 * encadenan con {@value GameConfig#BARREL_CHAIN_DELAY_SECONDS} s de
 * retraso— y hace el ruido de una explosión (radio 10, M1).
 *
 * <p>Es la pieza de <b>polimorfismo</b> del informe (doc 16 §M6): un
 * subtipo más de {@link Tile} con su propio {@link #onHit} —mismo mensaje,
 * clase distinta, resultado distinto— junto a {@link DestructibleBlock} y
 * los muros. La explosión en sí la orquesta el {@link ve.ucab.crystalheist.World}
 * (el tile es un valor inmutable: no tiene efectos), al estilo de
 * {@link ve.ucab.crystalheist.World#destroyBlockAt}.</p>
 *
 * <p>Inmutable como todo tile: cada impacto produce una copia con el HP
 * reducido o el piso que queda al romperse. Con
 * {@value GameConfig#BARREL_HP} = 1 cualquier impacto lo rompe, pero la
 * copia parcial existe por completitud (y por si el playtest sube el HP).</p>
 */
public final class ExplosiveBarrel implements Tile {

    private final int hp;

    /**
     * @param hp puntos de vida del barril (&ge; 1)
     */
    public ExplosiveBarrel(int hp) {
        if (hp < 1) {
            throw new IllegalArgumentException("el barril necesita al menos 1 de HP: " + hp);
        }
        this.hp = hp;
    }

    /** @return HP restante del barril. */
    public int hp() {
        return hp;
    }

    /** @return {@code false}: como un bloque, estorba el camino hasta que detonó. */
    @Override
    public boolean isWalkable() {
        return false; // como un bloque: estorba el camino hasta que detonó
    }

    /** @return {@code true}: cuenta como bloque para validación y {@code crateCount}. */
    @Override
    public boolean isDestructible() {
        return true; // cuenta como bloque para validación y crateCount
    }

    /**
     * OnHit propio (polimorfismo, doc 16 §M6): igual que un bloque
     * destructible acumula daño, pero al romperse deja un barril menos —no
     * una copia de {@link DestructibleBlock}— y el {@link
     * ve.ucab.crystalheist.World} lo detona en su puerta única de rotura.
     *
     * @param damage puntos de daño recibidos (&ge; 0)
     * @return copia con HP reducido, o {@link FloorTile} si se rompió
     */
    @Override
    public Tile onHit(int damage) {
        int restante = hp - damage;
        return restante <= 0 ? FloorTile.INSTANCE : new ExplosiveBarrel(restante);
    }

    /**
     * Código de protocolo 4 (F4 M6, V9): el barril viaja en la cuadrícula de
     * {@code MatchStart} como un byte más; el cliente lo reconstruye con
     * {@link Tile#fromCode}.
     */
    @Override
    public byte code() {
        return 4;
    }
}