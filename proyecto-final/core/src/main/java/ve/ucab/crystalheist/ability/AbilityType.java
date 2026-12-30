package ve.ucab.crystalheist.ability;

/**
 * Tipo de habilidad especial (doc 02 §6: el evento
 * {@code AbilityUsed(heroId, tipo)} lo lleva).
 */
public enum AbilityType {

    /** Tirador: disparo perforante que atraviesa hasta 3 bloques (RF-06a). */
    PIERCING_SHOT,
    /** Tanque: escudo temporal y embestida (RF-06b). */
    TANK_SHIELD,
    /** Saboteador: muro artificial que altera rutas (RF-06c). */
    ARTIFICIAL_WALL
}
