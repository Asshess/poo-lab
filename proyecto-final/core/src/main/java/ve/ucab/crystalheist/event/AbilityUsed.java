package ve.ucab.crystalheist.event;

import ve.ucab.crystalheist.ability.AbilityType;

/**
 * Un héroe activó su habilidad especial (doc 02 §6).
 */
public record AbilityUsed(int heroId, AbilityType type) implements GameEvent {
}
