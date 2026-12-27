package ve.ucab.crystalheist.net;

/**
 * Tipos de mensaje del protocolo de F2 (tabla canónica en la sección 4 de
 * {@code docs/PROMPT-F2.md}; framing y reglas en el doc 04 §4).
 *
 * <p>El byte de tipo que viaja por la red es el {@link #ordinal()} de la
 * constante, en el orden declarado aquí. Añadir un tipo se hace al final de
 * la enumeración; mover o reordenar constantes es un cambio de protocolo
 * (sube {@link Protocol#VERSION}).</p>
 */
public enum MessageType {

    // Cliente → Servidor
    /** Primer mensaje de toda conexión: versión, nombre y clave. */
    HELLO,
    /** Elegir clase en el lobby. */
    CHOOSE_CLASS,
    /** Marcar listo / no listo en el lobby. */
    READY_TOGGLE,
    /** Opciones de la partida (estilo de mapa, modo); solo anfitrión. */
    CONFIGURE_MATCH,
    /** Intención de movimiento (bitmask de direcciones + secuencia). */
    MOVE_INTENT,
    /** Disparo primario en una dirección. */
    SHOOT_INTENT,
    /** Habilidad especial, con dirección opcional. */
    ABILITY_INTENT,
    /** Medición de latencia. */
    PING,
    /** Salir (lobby o partida). */
    LEAVE,

    // Servidor → Cliente
    /** Conexión aceptada: lleva el id del cliente. */
    HELLO_ACCEPTED,
    /** El cliente entró en la sala: código, anfitrión y slot. */
    ROOM_JOINED,
    /** Cualquier cambio en el lobby. */
    ROOM_UPDATE,
    /** Inicio de la partida: mapa completo generado por el servidor. */
    MATCH_START,
    /** Estado absoluto del mundo (20 Hz). */
    SNAPSHOT,
    /** Evento de juego para efectos y sonido. */
    GAME_EVENT,
    /** Fin de la partida (definido en F2; se envía en F3). */
    MATCH_END,
    /** Eco de {@link MessageType#PING}. */
    PONG,
    /** Rechazo con un código de error. */
    ERROR_MSG,

    // F3 fase 7: salas múltiples (apéndice al final — ordinales estables)

    /** Cliente → Servidor: partida rápida (15 §3). */
    QUICK_PLAY,
    /** Cliente → Servidor: crear sala pública o privada (15 §6). */
    CREATE_ROOM,
    /** Cliente → Servidor: unirse con código de 4 letras (15 §4). */
    JOIN_ROOM,
    /** Cliente → Servidor: pedir la lista de salas públicas (15 §6). */
    LIST_ROOMS,
    /** Cliente → Servidor: revancha tras la partida (15 §2). */
    REMATCH,

    /** Servidor → Cliente: respuesta a {@link MessageType#LIST_ROOMS}. */
    ROOM_LIST;

    /**
     * Devuelve el tipo que corresponde a un byte de red.
     *
     * @param code byte leído de la red
     * @return el tipo, o {@code null} si no existe (mensaje desconocido)
     */
    public static MessageType fromCode(int code) {
        if (code < 0 || code >= values().length) {
            return null;
        }
        return values()[code];
    }
}
