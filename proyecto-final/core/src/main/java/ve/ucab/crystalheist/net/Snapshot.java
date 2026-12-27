package ve.ucab.crystalheist.net;

import java.util.List;
import ve.ucab.crystalheist.guard.GuardStateType;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.model.Direction;

/**
 * Estado absoluto del mundo, enviado a 20 Hz (doc 04 §4: posiciones
 * absolutas, no deltas, para tolerar pérdidas de estado).
 *
 * <p>Las posiciones viajan en <b>décimas de casilla</b> ({@code short}).
 * Desde F3 el snapshot lleva además los cristales ({@code crystals[]}) y,
 * por héroe, los cristales que carga ({@code carried}), los depositados
 * ({@code deposited}, fase 2) y los ticks de respawn si está muerto
 * ({@code respawnTicks}, fase 2); los guardias ({@code guards[]}) y las
 * trampas activas ({@code traps[]}) se añaden en la fase 3. Los bonus se
 * añaden en la fase 4.</p>
 *
 * @param tick número de tick del servidor
 * @param heroes héroes del mundo
 * @param projectiles proyectiles en vuelo
 * @param crystals cristales del mundo (sueltos y llevados)
 * @param guards guardias de la partida (fase 3; los muertos viajan con
 *               {@code hp == 0} hasta su reaparición, 05 §5)
 * @param traps trampas activas del Saboteador (fase 3)
 */
public record Snapshot(long tick, List<SnapshotHero> heroes,
                       List<SnapshotProjectile> projectiles,
                       List<SnapshotCrystal> crystals,
                       List<SnapshotGuard> guards,
                       List<SnapshotTrap> traps) implements Message {

    public Snapshot {
        heroes = List.copyOf(heroes);
        projectiles = List.copyOf(projectiles);
        crystals = List.copyOf(crystals);
        guards = List.copyOf(guards);
        traps = List.copyOf(traps);
    }

    /**
     * Constructor sin guardias ni trampas (modo solo, tests y demos):
     * equivale a un snapshot de la fase 2.
     */
    public Snapshot(long tick, List<SnapshotHero> heroes,
            List<SnapshotProjectile> projectiles, List<SnapshotCrystal> crystals) {
        this(tick, heroes, projectiles, crystals, List.of(), List.of());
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
     * @param carried cristales en el inventario (F3 fase 1: peso y brillo)
     * @param deposited cristales llevados a su Zona de Escape (F3 fase 2:
     *                  puntaje, RF-11)
     * @param respawnTicks ticks de respawn restantes si el héroe está
     *                     {@link HeroState#DEAD} (F3 fase 2, RF-17); 0 en
     *                     cualquier otro estado
     */
    public record SnapshotHero(int id, short xTenths, short yTenths, short hp,
                               boolean alive, HeroState state, HeroClass heroClass,
                               int carried, int deposited, int respawnTicks) {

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

    /**
     * Un cristal dentro del snapshot (F3 fase 1).
     *
     * @param id id del cristal
     * @param xTenths posición X en décimas de casilla (la del portador si lo
     *                lleva: el servidor los hace seguir)
     * @param yTenths posición Y en décimas de casilla
     * @param carrierId id del héroe que lo lleva, o -1 si está suelto
     */
    public record SnapshotCrystal(int id, short xTenths, short yTenths, int carrierId) {
    }

    /**
     * Un guardia dentro del snapshot (F3 fase 3, RF-07…09). Los guardias
     * muertos viajan con {@code hp == 0}: el cliente los oculta hasta su
     * reaparición (05 §5), que llega con HP completo en su punto de patrulla.
     *
     * @param id id del guardia
     * @param xTenths posición X en décimas de casilla
     * @param yTenths posición Y en décimas de casilla
     * @param hp vida actual; 0 indica muerto
     * @param state estado de la máquina de estados (Patrulla / Persecución /
     *              Búsqueda) para el signo «!»/«?» y el cono de visión
     * @param facingXTenths componente X de la mirada en décimas de casilla
     *                      (el cono se dibuja alrededor de esta dirección)
     * @param facingYTenths componente Y de la mirada en décimas de casilla
     */
    public record SnapshotGuard(int id, short xTenths, short yTenths, short hp,
                                GuardStateType state,
                                short facingXTenths, short facingYTenths) {

        public SnapshotGuard {
            if (state == null) {
                throw new NullPointerException("state no puede ser null");
            }
        }
    }

    /**
     * Una trampa activa del Saboteador dentro del snapshot (F3 fase 3,
     * RF-06c). La posición es la casilla exacta (no lleva décimas).
     *
     * @param id id de la trampa
     * @param col columna de la casilla
     * @param row fila de la casilla
     */
    public record SnapshotTrap(int id, short col, short row) {
    }
}
