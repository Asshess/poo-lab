package ve.ucab.crystalheist.event;

/**
 * Un guardia perdió de vista a su objetivo y pasó a Búsqueda (doc 02 §6,
 * 05 §2: 1 s sin verlo). El cliente lo convierte en el signo «?» y el
 * sonido de pérdida (F4).
 *
 * @param guardId id del guardia que perdió el objetivo
 */
public record GuardLostTarget(int guardId) implements GameEvent {
}
