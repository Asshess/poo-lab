package ve.ucab.crystalheist.net;

/**
 * Rechazo del servidor con un {@link ErrorCode} (doc 15 §6). El cliente lo
 * muestra como mensaje claro en pantalla; si el error fue
 * {@link ErrorCode#VERSION_INCOMPATIBLE} o {@link ErrorCode#CLAVE_INCORRECTA},
 * el servidor además cierra la conexión.
 *
 * @param code código de error
 */
public record ErrorMsg(ErrorCode code) implements Message {

    public ErrorMsg {
        if (code == null) {
            throw new NullPointerException("code no puede ser null");
        }
    }

    /** Tipo de mensaje: {@link MessageType#ERROR_MSG}. */
    @Override
    public MessageType type() {
        return MessageType.ERROR_MSG;
    }
}
