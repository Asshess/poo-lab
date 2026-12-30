package ve.ucab.crystalheist.event;

/**
 * Un guardia detectó a un héroe y pasó a Persecución (doc 02 §6, RF-09,
 * 05 §2). El cliente lo convierte en el signo «!» sobre el guardia y el
 * sonido de alerta (F4).
 *
 * @param guardId id del guardia que detectó
 * @param heroId  id del héroe detectado
 */
public record GuardAlerted(int guardId, int heroId) implements GameEvent {
}
