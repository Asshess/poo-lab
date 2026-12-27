package ve.ucab.crystalheist.net;

/**
 * Códigos de error que viajan en {@link ErrorMsg} (doc 15 §6).
 *
 * <p>Los códigos de salas múltiples ({@link #SALA_NO_EXISTE},
 * {@link #SALA_LLENA}, {@link #SALA_EN_PARTIDA}) los usa el gestor de salas
 * de F3 fase 7.</p>
 */
public enum ErrorCode {

    /** El {@code protocolVersion} del {@link Hello} no coincide. */
    VERSION_INCOMPATIBLE,
    /** La clave del servidor no coincide. */
    CLAVE_INCORRECTA,
    /** Nombre vacío, largo o con caracteres no permitidos. */
    NOMBRE_INVALIDO,
    /** Se alcanzó el tope de conexiones totales del servidor. */
    SERVIDOR_LLENO,
    /** El comando de opciones lo envió quien no es anfitrión. */
    NO_ERES_ANFITRION,
    /** La conexión superó el límite de mensajes por segundo. */
    DEMASIADAS_SOLICITUDES,
    /** La sala ya está en partida y no admite cambios de lobby. */
    SALA_EN_PARTIDA,
    /** La sala ya tiene 3 jugadores. */
    SALA_LLENA,
    /**
     * El código de sala no existe (F3 fase 7: {@code JoinRoom} con un código
     * inexistente o de una sala ya cerrada).
     */
    SALA_NO_EXISTE,
    /** El servidor se está cerrando (p. ej. el anfitrión LAN cerró la partida). */
    SERVIDOR_CERRADO;

    /**
     * Devuelve el código que corresponde a un byte de red.
     *
     * @param code byte leído de la red
     * @return el código, o {@code null} si no existe
     */
    public static ErrorCode fromCode(int code) {
        if (code < 0 || code >= values().length) {
            return null;
        }
        return values()[code];
    }
}
