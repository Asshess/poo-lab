package ve.ucab.crystalheist.net;

import java.util.List;
import ve.ucab.crystalheist.guard.GuardStateType;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.item.Bonus;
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
 * trampas activas ({@code traps[]}) se añaden en la fase 3; los bonus sueltos
 * ({@code bonuses[]}) y los efectos activos por héroe ({@code camouflaged},
 * {@code boosterTicks}, {@code superchargeTicks}) en la fase 4 (RF-18..20).
 * Desde F4 M7 (V9) cada guardia viaja con su {@code kind} (0 = común,
 * 1 = sabueso) y las cámaras de seguridad van en {@code cameras[]}.</p>
 *
 * @param tick número de tick del servidor
 * @param heroes héroes del mundo
 * @param projectiles proyectiles en vuelo
 * @param crystals cristales del mundo (sueltos y llevados)
 * @param guards guardias de la partida (fase 3; los muertos viajan con
 *               {@code hp == 0} hasta su reaparición, 05 §5)
 * @param traps trampas activas del Saboteador (fase 3)
 * @param bonuses bonus sueltos en el mapa (fase 4, RF-18); los recogidos
 *                desaparecen de la lista
 * @param cameras cámaras de seguridad fijas en muros (F4 M7, V9); vacía con
 *                el flag {@code guardVariety} apagado
 */
public record Snapshot(long tick, List<SnapshotHero> heroes,
                       List<SnapshotProjectile> projectiles,
                       List<SnapshotCrystal> crystals,
                       List<SnapshotGuard> guards,
                       List<SnapshotTrap> traps,
                       List<SnapshotBonus> bonuses,
                       List<SnapshotCamera> cameras) implements Message {

    public Snapshot {
        heroes = List.copyOf(heroes);
        projectiles = List.copyOf(projectiles);
        crystals = List.copyOf(crystals);
        guards = List.copyOf(guards);
        traps = List.copyOf(traps);
        bonuses = List.copyOf(bonuses);
        cameras = List.copyOf(cameras);
    }

    /**
     * Constructor sin guardias, trampas ni bonus (modo solo, tests y demos):
     * equivale a un snapshot de la fase 2.
     */
    public Snapshot(long tick, List<SnapshotHero> heroes,
            List<SnapshotProjectile> projectiles, List<SnapshotCrystal> crystals) {
        this(tick, heroes, projectiles, crystals, List.of(), List.of(), List.of(),
                List.of());
    }

    /**
     * Constructor sin bonus (tests y demos): equivale a un snapshot de la
     * fase 3.
     */
    public Snapshot(long tick, List<SnapshotHero> heroes,
            List<SnapshotProjectile> projectiles, List<SnapshotCrystal> crystals,
            List<SnapshotGuard> guards, List<SnapshotTrap> traps) {
        this(tick, heroes, projectiles, crystals, guards, traps, List.of(), List.of());
    }

    /**
     * Constructor sin cámaras (F3…F4 M6, V8 y anteriores): equivale a un
     * snapshot de la fase 4.
     */
    public Snapshot(long tick, List<SnapshotHero> heroes,
            List<SnapshotProjectile> projectiles, List<SnapshotCrystal> crystals,
            List<SnapshotGuard> guards, List<SnapshotTrap> traps,
            List<SnapshotBonus> bonuses) {
        this(tick, heroes, projectiles, crystals, guards, traps, bonuses, List.of());
    }

    /** Tipo de mensaje: {@link MessageType#SNAPSHOT}. */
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
     * @param carried <b>unidades de peso</b> en el inventario (F3 fase 1:
     *                  peso y brillo; desde V7, F4 M5: suma de kinds — el
     *                  cristal mayor cuenta 3—, así el halo del cliente
     *                  «brilla como tres» sin lógica extra. Con el flag
     *                  {@code bigCrystal} apagado coincide con el número de
     *                  cristales)
     * @param deposited cristales llevados a su Zona de Escape (F3 fase 2:
     *                  puntaje, RF-11; desde V7 suma unidades de peso — el
     *                  cristal mayor deposita 3—)
     * @param respawnTicks ticks de respawn restantes si el héroe está
     *                     {@link HeroState#DEAD} (F3 fase 2, RF-17); 0 en
     *                     cualquier otro estado
     * @param camouflaged si el camuflaje está activo (F3 fase 4, RF-20): el
     *                    cliente lo dibuja translúcido y sin halo de brillo
     * @param boosterTicks ticks de Propulsor restantes (F3 fase 4, RF-19); el
     *                     cliente los convierte a segundos dividiendo por
     *                     {@link ve.ucab.crystalheist.rules.GameConfig#TICK_RATE}
     * @param superchargeTicks ticks de la ventana «cooldown a cero» del
     *                         Supercargador restantes (F3 fase 4, RF-19)
     */
    public record SnapshotHero(int id, short xTenths, short yTenths, short hp,
                               boolean alive, HeroState state, HeroClass heroClass,
                               int carried, int deposited, int respawnTicks,
                               boolean camouflaged, short boosterTicks,
                               short superchargeTicks) {

        public SnapshotHero {
            if (state == null) {
                throw new NullPointerException("state no puede ser null");
            }
            if (heroClass == null) {
                throw new NullPointerException("heroClass no puede ser null");
            }
        }

        /**
         * Constructor sin efectos de bonus (tests y demos): equivale a un
         * héroe de la fase 3.
         */
        public SnapshotHero(int id, short xTenths, short yTenths, short hp,
                boolean alive, HeroState state, HeroClass heroClass,
                int carried, int deposited, int respawnTicks) {
            this(id, xTenths, yTenths, hp, alive, state, heroClass, carried,
                    deposited, respawnTicks, false, (short) 0, (short) 0);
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
     * Un cristal dentro del snapshot (F3 fase 1; F4 M5 añade {@code kind}).
     *
     * @param id id del cristal
     * @param xTenths posición X en décimas de casilla (la del portador si lo
     *                lleva: el servidor los hace seguir)
     * @param yTenths posición Y en décimas de casilla
     * @param carrierId id del héroe que lo lleva, o -1 si está suelto
     * @param kind kind del cristal (F4 M5, doc 16 §M5): 1 = normal,
     *             3 = mayor de la sobrecarga (vale y pesa 3). El cliente lo
     *             pinta más grande; lo valida el codec al decodificar
     */
    public record SnapshotCrystal(int id, short xTenths, short yTenths, int carrierId,
                                  int kind) {

        public SnapshotCrystal {
            if (kind != ve.ucab.crystalheist.item.Crystal.KIND_NORMAL
                    && kind != ve.ucab.crystalheist.item.Crystal.KIND_MAYOR) {
                throw new IllegalArgumentException("kind de cristal inválido: " + kind);
            }
        }

        /**
         * Constructor de cristal normal (F3): equivale a {@code kind = 1}.
         * Lo usan los tests y el codec de mensajes viejos.
         */
        public SnapshotCrystal(int id, short xTenths, short yTenths, int carrierId) {
            this(id, xTenths, yTenths, carrierId,
                    ve.ucab.crystalheist.item.Crystal.KIND_NORMAL);
        }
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
     * @param kind variante del guardia (F4 M7, V9): 0 = guardia común (cono
     *             de visión), 1 = sabueso (no ve: el cliente pinta su
     *             variante y <b>no</b> dibuja cono)
     */
    public record SnapshotGuard(int id, short xTenths, short yTenths, short hp,
                                GuardStateType state,
                                short facingXTenths, short facingYTenths,
                                int kind) {

        public SnapshotGuard {
            if (state == null) {
                throw new NullPointerException("state no puede ser null");
            }
            if (kind < 0 || kind > 1) {
                throw new IllegalArgumentException("kind de guardia inválido: " + kind);
            }
        }

        /**
         * Constructor de guardia común (F3…F4 M6): equivale a
         * {@code kind = 0}. Lo usan los tests y el código anterior a V9.
         */
        public SnapshotGuard(int id, short xTenths, short yTenths, short hp,
                GuardStateType state, short facingXTenths, short facingYTenths) {
            this(id, xTenths, yTenths, hp, state, facingXTenths, facingYTenths, 0);
        }
    }

    /**
     * Una cámara de seguridad dentro del snapshot (F4 M7, doc 16 §M7, V9).
     * Fija en la casilla de un muro: la posición no cambia; lo que gira es
     * el cono, y su ángulo actual viaja para que el cliente lo pinte.
     *
     * @param id id de la cámara
     * @param xTenths posición X en décimas de casilla (centro de la casilla
     *                de muro)
     * @param yTenths posición Y en décimas de casilla
     * @param angleTenths ángulo del eje del cono en décimas de grado
     *                    ({@code [0, 3600)}; 0 = este, crece hacia el sur —
     *                    coordenadas de pantalla—); el cliente lo convierte
     *                    a grados dividiendo por 10
     */
    public record SnapshotCamera(int id, short xTenths, short yTenths,
                                 short angleTenths) {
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

    /**
     * Un bonus suelto en el mapa dentro del snapshot (F3 fase 4, RF-18). No
     * se interpola: los bonus están quietos en la casilla donde cayó el
     * bloque (mismo criterio que las trampas).
     *
     * @param id id del bonus
     * @param xTenths posición X en décimas de casilla (centro de la casilla)
     * @param yTenths posición Y en décimas de casilla
     * @param typeCode tipo del bonus ({@code 0..3}, ver {@link Bonus#CODE_HEALTH}):
     *                 el cliente pinta un color por tipo
     */
    public record SnapshotBonus(int id, short xTenths, short yTenths, int typeCode) {

        public SnapshotBonus {
            if (typeCode < Bonus.CODE_HEALTH || typeCode > Bonus.CODE_CAMOUFLAGE) {
                throw new IllegalArgumentException(
                        "código de bonus fuera de rango: " + typeCode);
            }
        }
    }
}
