package ve.ucab.crystalheist.model;

import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.event.BlockDestroyed;
import ve.ucab.crystalheist.event.HeroDamaged;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.map.FloorTile;
import ve.ucab.crystalheist.map.Tile;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Proyectil con colisión por barrido (tarea 1.5): avanza casilla a casilla
 * siguiendo los cruces de frontera de la retícula (DDA), de modo que a
 * cualquier velocidad no atraviesa un muro de 1 casilla.
 *
 * <p>Reglas de impacto:</p>
 * <ul>
 *   <li><b>Héroe</b> (que no sea el dueño): recibe el daño vía
 *       {@link Character#takeDamage} y el proyectil desaparece.</li>
 *   <li><b>Bloque destructible</b>: recibe {@code damage}
 *       ({@link Tile#onHit}); si se rompe, la celda pasa a piso en la
 *       retícula del mundo y se emite {@link BlockDestroyed}. Un proyectil
 *       perforante atraviesa hasta {@code pierceLeft} bloques y se detiene
 *       en el siguiente (RF-06a).</li>
 *   <li><b>Muro</b> (fijo o artificial): el proyectil se detiene en su cara.</li>
 * </ul>
 */
public final class Projectile extends Entity {

    /** Tolerancia para no dar vueltas al llegar exactamente a una frontera. */
    private static final float EPS = 1e-6f;

    private final int ownerId;
    private final int damage;
    private int pierceLeft;
    private boolean alive = true;

    /**
     * @param id        identificador único en la partida
     * @param position  posición de salida (normalmente la del héroe)
     * @param direction dirección de vuelo (se normaliza)
     * @param ownerId   héroe que disparó (el proyectil no se pega a él)
     * @param damage    daño a héroes y a bloques
     * @param pierceLeft bloques destructibles que puede atravesar (0 = primario)
     */
    public Projectile(int id, Vec2 position, Vec2 direction, int ownerId,
            int damage, int pierceLeft) {
        super(id, position);
        if (direction.length() == 0f) {
            throw new IllegalArgumentException("la dirección no puede ser cero");
        }
        if (damage < 1) {
            throw new IllegalArgumentException("el daño debe ser >= 1: " + damage);
        }
        if (pierceLeft < 0) {
            throw new IllegalArgumentException("los perforaciones no pueden ser negativas: " + pierceLeft);
        }
        this.ownerId = ownerId;
        this.damage = damage;
        this.pierceLeft = pierceLeft;
        setVelocity(direction.normalized().times(GameConfig.PROJECTILE_SPEED));
    }

    /** @return true si el proyectil sigue en vuelo. */
    public boolean isAlive() {
        return alive;
    }

    /** @return el héroe dueño del proyectil. */
    public int ownerId() {
        return ownerId;
    }

    /** @return daño por impacto. */
    public int damage() {
        return damage;
    }

    /** @return perforaciones restantes. */
    public int pierceLeft() {
        return pierceLeft;
    }

    @Override
    public Rect bounds() {
        float s = GameConfig.PROJECTILE_SIZE;
        return new Rect(position().x() - s / 2f, position().y() - s / 2f, s, s);
    }

    /**
     * Vuela el proyectil un tick: barrido casilla a casilla con resolución
     * de impactos (doc 02 §8, paso 4).
     */
    @Override
    public void update(float dt, World world) {
        if (!alive) {
            return;
        }
        Vec2 dir = velocity().normalized();
        float remaining = velocity().length() * dt;
        float px = position().x();
        float py = position().y();
        while (alive && remaining > EPS) {
            float tNext = Math.min(
                    Math.min(nextBoundary(px, dir.x()), nextBoundary(py, dir.y())),
                    remaining);
            float qx = px + dir.x() * tNext;
            float qy = py + dir.y() * tNext;
            remaining -= tNext;

            Hero victim = world.heroOnSegment(px, py, qx, qy, ownerId);
            if (victim != null) {
                victim.takeDamage(damage);
                world.emitEvent(new HeroDamaged(victim.id(), damage));
                px = qx;
                py = qy;
                alive = false;
                break;
            }
            px = qx;
            py = qy;
            int col = (int) Math.floor(px);
            int row = (int) Math.floor(py);
            if (!world.isWalkable(col, row)) {
                hitTile(world, col, row);
                if (!alive) {
                    break;
                }
            }
        }
        setPosition(new Vec2(px, py));
    }

    /**
     * Impacta contra un tile no pisable: bloque (daño + posible perforación)
     * o muro (parada).
     */
    private void hitTile(World world, int col, int row) {
        Tile tile = world.tileAt(col, row);
        if (tile.isDestructible()) {
            Tile after = tile.onHit(damage);
            if (after instanceof FloorTile) {
                world.placeTile(col, row, after);
                world.emitEvent(new BlockDestroyed(col, row));
            } else {
                world.placeTile(col, row, after);
            }
            // Solo atraviesa si le quedan perforaciones Y la celda quedó piso;
            // si el bloque sobrevive, el proyectil se queda en su cara.
            if (pierceLeft > 0 && world.isWalkable(col, row)) {
                pierceLeft--;
                return;
            }
        }
        alive = false;
    }

    /**
     * Distancia (a lo largo del vector {@code dir}, de longitud 1) hasta la
     * próxima frontera vertical de la retícula en la coordenada {@code coord}.
     */
    private static float nextBoundary(float coord, float dir) {
        int cell = (int) Math.floor(coord);
        if (dir > 0f) {
            return (cell + 1f - coord) / dir;
        }
        if (dir < 0f) {
            return (cell - coord) / dir;
        }
        return Float.POSITIVE_INFINITY;
    }
}
