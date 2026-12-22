package ve.ucab.crystalheist.net;

/**
 * Respuesta del servidor a un {@link Hello} válido: la conexión está
 * aceptada y se asigna un id a ese cliente.
 *
 * @param yourId id asignado a este cliente por el servidor
 */
public record HelloAccepted(int yourId) implements Message {

    @Override
    public MessageType type() {
        return MessageType.HELLO_ACCEPTED;
    }
}
