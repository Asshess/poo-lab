package ve.ucab.crystalheist.model;

import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.event.BlockDestroyed;
import ve.ucab.crystalheist.event.HeroDamaged;
import ve.ucab.crystalheist.guard.Guard;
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
 *   <li><b>Guardia</b> (fase 3, RF-16): recibe el daño vía
 *       {@link Character#takeDamage} y el proyectil desaparece; los
 *       guardias abatidos reaparecen en su punto de patrulla (05 §5).</li>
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

    /**
     * Desplazamiento (en casillas) para decidir a qué celda pertenece un punto
     * que cae justo sobre una frontera: al viajar hacia el oeste/norte, el
     * punto en la frontera ya pertenece a la celda recién cruzada.
     */
    private static final float CELL_EPS = 1e-4f;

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

    /**
     * @return área cuadrada de {@link GameConfig#PROJECTILE_SIZE} centrada en
     *         la posición (colisión con héroes y guardias)
     */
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
                // F3 fase 5: el proyectil atribuye el golpe a su dueño
                // (ownerId) para que el World acredite la baja al matar
                // (stats del MatchEnd, RF-21). heroOnSegment ya excluye al
                // dueño, así que la víctima siempre es un rival.
                victim.takeDamage(damage, ownerId);
                world.emitEvent(new HeroDamaged(victim.id(), damage));
                // S10 (F4 fase 5): el golpe cuenta para las stats del
                // MatchEnd del dueño (mismo criterio que la trampa: se
                // conta el golpe que alcanza).
                world.creditDamage(ownerId, damage);
                px = qx;
                py = qy;
                alive = false;
                break;
            }
            // Fase 3: los proyectiles también golpean guardias (RF-16: se
            // pueden abatir con disparos; sin exclusión de dueño porque los
            // guardias no disparan). Sin evento GuardDamaged: no está en el
            // catálogo de 02 §6.
            Guard guardVictim = world.guardOnSegment(px, py, qx, qy);
            if (guardVictim != null) {
                guardVictim.takeDamage(damage);
                px = qx;
                py = qy;
                alive = false;
                break;
            }
            px = qx;
            py = qy;
            int col = cellAt(px, dir.x());
            int row = cellAt(py, dir.y());
            if (!world.map().inBounds(col, row)) {
                // Regresión (F3 fase 5, runbook demo-f3-fase-5): un disparo
                // desde la columna del borde sale de la retícula; los mapas
                // generados no tienen borde completo de muro. isWalkable da
                // el exterior por muro (false), pero hitTile llamaba a
                // tileAt fuera de rango y congelaba el hilo de la sala.
                // Fuera del mapa el proyectil se pierde.
                alive = false;
                break;
            }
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
                // Rotura centralizada en el World (RF-18): el drop de bonus
                // vive en un solo sitio, no en cada camino de rotura. El
                // bloque se acredita al dueño del proyectil (S10, F4).
                world.destroyBlockAt(col, row, ownerId);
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
     * Celda de una coordenada teniendo en cuenta la dirección: sobre una
     * frontera exacta, el punto recién cruzado pertenece a la celda hacia la
     * que se viaja (evita chequear la celda anterior al ir al oeste/norte).
     */
    private static int cellAt(float coord, float dir) {
        if (dir > 0f) {
            return (int) Math.floor(coord + CELL_EPS);
        }
        if (dir < 0f) {
            return (int) Math.floor(coord - CELL_EPS);
        }
        return (int) Math.floor(coord);
    }

    /**
     * Distancia (a lo largo del vector {@code dir}, de longitud 1) hasta la
     * próxima frontera de la retícula en la coordenada {@code coord}.
     *
     * <p>Hacia direcciones positivas la frontera es {@code floor(coord) + 1};
     * hacia negativas es {@code ceil(coord) - 1}: si el proyectil acaba de
     * cruzar una frontera y está en una coordenada entera, la siguiente
     * frontera está una casilla más allá (no en el mismo punto, que daría una
     * distancia 0 y colgaría el bucle).</p>
     */
    private static float nextBoundary(float coord, float dir) {
        if (dir > 0f) {
            int cell = (int) Math.floor(coord);
            return (cell + 1f - coord) / dir;
        }
        if (dir < 0f) {
            int cell = (int) Math.ceil(coord) - 1;
            return (cell - coord) / dir;
        }
        return Float.POSITIVE_INFINITY;
    }
}
