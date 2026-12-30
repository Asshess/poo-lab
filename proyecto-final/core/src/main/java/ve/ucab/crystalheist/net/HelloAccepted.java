package ve.ucab.crystalheist.net;

/**
 * Respuesta del servidor a un {@link Hello} válido: la conexión está
 * aceptada y se asigna un id a ese cliente.
 *
 * @param yourId id asignado a este cliente por el servidor
 * @param devMode {@code true} si el servidor arrancó con {@code --dev}
 *                (doc 16 §2): el anfitrión ve entonces el panel de
 *                interruptores M1-M9 en el lobby; sin {@code --dev} los
 *                jugadores solo ven mutador y estilo de mapa
 */
public record HelloAccepted(int yourId, boolean devMode) implements Message {

    /** Tipo de mensaje: {@link MessageType#HELLO_ACCEPTED}. */
    @Override
    public MessageType type() {
        return MessageType.HELLO_ACCEPTED;
    }
}