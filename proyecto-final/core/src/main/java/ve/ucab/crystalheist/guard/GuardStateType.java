package ve.ucab.crystalheist.guard;

/**
 * Los tres estados de la máquina de estados de un guardia (05 §2, patrón
 * {@link GuardState}): patrulla, persecución y búsqueda.
 *
 * <p>El código ordinal viaja en el {@code Snapshot} (byte de red) para que
 * el cliente dibuje el cono de visión y el signo de alerta sin conocer la
 * IA.</p>
 */
public enum GuardStateType {

    /** Recorre los waypoints de su ruta con A* (2.5 casillas/s). */
    PATROL,

    /** Persigue al héroe detectado con A* y lo daña al colisionar (4.0 casillas/s). */
    CHASE,

    /** Va a la última posición conocida y gira mirando (3.0 casillas/s). */
    SEARCH;

    /**
     * Devuelve el estado que corresponde a un byte de red.
     *
     * @param code byte leído de la red
     * @return el estado, o {@code null} si no existe
     */
    public static GuardStateType fromCode(int code) {
        if (code < 0 || code >= values().length) {
            return null;
        }
        return values()[code];
    }
}