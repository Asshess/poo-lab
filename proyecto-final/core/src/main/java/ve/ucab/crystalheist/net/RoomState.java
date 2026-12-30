package ve.ucab.crystalheist.net;

/**
 * Estados de la sala (máquina de estados del servidor, doc 15 §5):
 * {@code OPEN → COUNTDOWN → IN_MATCH → FINISHED → OPEN} (y {@code CLOSED}
 * cuando la sala vacía cumple el plazo de cierre).
 */
public enum RoomState {

    /** Lobby abierto: se elige clase, se marca listo. */
    OPEN,
    /** Cuenta regresiva 3-2-1 antes de empezar. */
    COUNTDOWN,
    /** Partida en curso. */
    IN_MATCH,
    /** Partida terminada: la sala vuelve al lobby. */
    FINISHED,
    /** Sala cerrada (vacía demasiado tiempo). */
    CLOSED;

    /**
     * Devuelve el estado que corresponde a un byte de red.
     *
     * @param code byte leído de la red
     * @return el estado, o {@code null} si no existe
     */
    public static RoomState fromCode(int code) {
        if (code < 0 || code >= values().length) {
            return null;
        }
        return values()[code];
    }
}
