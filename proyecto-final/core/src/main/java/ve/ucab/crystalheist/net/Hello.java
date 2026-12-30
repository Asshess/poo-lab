package ve.ucab.crystalheist.net;

/**
 * Primer mensaje de toda conexión (doc 15 §6): el servidor verifica
 * versión, clave y nombre antes de aceptar cualquier otra cosa. Si no
 * llega en 5 s, el servidor cierra la conexión (doc 15 §7).
 *
 * @param protocolVersion versión que habla el cliente; debe ser
 *                        {@link Protocol#VERSION}
 * @param name nombre visible del jugador (1–16 caracteres; validación en
 *             {@link HelloValidator})
 * @param serverPassword clave del servidor (puede ser vacía si el servidor
 *                        no exige clave)
 */
public record Hello(int protocolVersion, String name, String serverPassword)
        implements Message {

    public Hello {
        if (name == null) {
            throw new NullPointerException("name no puede ser null");
        }
        if (serverPassword == null) {
            throw new NullPointerException("serverPassword no puede ser null");
        }
    }

    /** Tipo de mensaje: {@link MessageType#HELLO}. */
    @Override
    public MessageType type() {
        return MessageType.HELLO;
    }
}
