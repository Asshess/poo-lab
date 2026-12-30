package ve.ucab.crystalheist.guard;

import ve.ucab.crystalheist.World;

/**
 * Estado de la máquina de estados de un guardia (patrón <b>State</b>,
 * 05 §2 y doc 02 §2): cada estado aporta su velocidad y su comportamiento,
 * y el {@link Guard} delega en él sin conocer los detalles. Las tres
 * implementaciones ({@link PatrolState}, {@link ChaseState},
 * {@link SearchState}) son sin estado: todos los datos (ruta, último
 * objetivo conocido, temporizadores) viven en el guardia, así que cada
 * implementación es un monolito reutilizable.
 *
 * <p>Las transiciones las decide cada estado en su {@code update} y las
 * ejecuta con {@link Guard#setState}: detección de un héroe → Persecución;
 * 1 s sin verlo → Búsqueda (05 §2 manda sobre 01 §4.5; ver
 * {@link ve.ucab.crystalheist.rules.GameConfig#GUARD_LOSE_SIGHT_SECONDS});
 * 3 s en Búsqueda sin verlo → Patrulla.</p>
 */
public interface GuardState {

    /** @return el tipo de estado (lo lleva el {@code Snapshot} como byte). */
    GuardStateType type();

    /**
     * Un tick de este estado: percibe, decide la transición y mueve al
     * guardia. Lo llama {@link Guard#update} con el reloj del mundo.
     *
     * @param guard el guardia (datos compartidos: ruta, objetivo, timers)
     * @param world el mundo (héroes, retícula viva, eventos)
     * @param dt    segundos del tick
     */
    void update(Guard guard, World world, float dt);
}