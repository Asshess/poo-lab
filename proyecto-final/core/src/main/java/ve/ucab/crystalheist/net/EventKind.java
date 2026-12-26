package ve.ucab.crystalheist.net;

/**
 * Tipos de evento de juego que viajan en {@link GameEventMsg} (catálogo en
 * el doc 02 §6; en F2 se envían los que el {@code World} ya emite).
 */
public enum EventKind {

    /** Un héroe recibió daño (daño entre jugadores o de proyectil). */
    HERO_DAMAGED,
    /** Un héroe activó su habilidad especial. */
    ABILITY_USED,
    /** Un bloque destructible se rompió: la casilla pasó a piso. */
    BLOCK_DESTROYED,
    /** El muro artificial del Saboteador fue rechazado. */
    WALL_REJECTED,
    /** Un cristal nació del Núcleo de Energía (F3 fase 1; la posición viaja en el snapshot). */
    CRYSTAL_SPAWNED,
    /** Un héroe recogió un cristal suelto (F3 fase 1). */
    CRYSTAL_PICKED;

    /**
     * Devuelve el tipo que corresponde a un byte de red.
     *
     * @param code byte leído de la red
     * @return el tipo, o {@code null} si no existe
     */
    public static EventKind fromCode(int code) {
        if (code < 0 || code >= values().length) {
            return null;
        }
        return values()[code];
    }
}
