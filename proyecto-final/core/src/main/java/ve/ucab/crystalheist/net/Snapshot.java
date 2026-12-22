package ve.ucab.crystalheist.net;

import java.util.List;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.model.Direction;

/**
 * Estado absoluto del mundo, enviado a 20 Hz (doc 04 §4: posiciones
 * absolutas, no deltas, para tolerar pérdidas de estado).
 *
 * <p>Las posiciones viajan en <b>décimas de casilla</b> ({@code short});
 * en F2 no hay cristales, guardias ni bonus (llegan en F3).</p>
 *
 * @param tick número de tick del servidor
 * @param heroes héroes del mundo
 * @param projectiles proyectiles en vuelo
 */
public record Snapshot(long tick, List<SnapshotHero> heroes,
                       List<SnapshotProjectile> projectiles) implements Message {

    public Snapshot {
        heroes = List.copyOf(heroes);
        projectiles = List.copyOf(projectiles);
    }

    @Override
    public MessageType type() {
        return MessageType.SNAPSHOT;
    }

    /**
     * Un héroe dentro del snapshot.
     *
     * @param id id del jugador
     * @param xTenths posición X en décimas de casilla
     * @param yTenths posición Y en décimas de casilla
     * @param hp vida actual (0..máximo de la clase)
     * @param alive si tiene vida
     * @param state activo / dormido (desconectado) / muerto
     * @param heroClass clase del héroe
     */
    public record SnapshotHero(int id, short xTenths, short yTenths, short hp,
                               boolean alive, HeroState state, HeroClass heroClass) {

        public SnapshotHero {
            if (state == null) {
                throw new NullPointerException("state no puede ser null");
            }
            if (heroClass == null) {
                throw new NullPointerException("heroClass no puede ser null");
            }
        }
    }

    /**
     * Un proyectil dentro del snapshot.
     *
     * @param id id del proyectil
     * @param xTenths posición X en décimas de casilla
     * @param yTenths posición Y en décimas de casilla
     * @param direction dirección de vuelo
     */
    public record SnapshotProjectile(int id, short xTenths, short yTenths,
                                     Direction direction) {

        public SnapshotProjectile {
            if (direction == null) {
                throw new NullPointerException("direction no puede ser null");
            }
        }
    }
}
