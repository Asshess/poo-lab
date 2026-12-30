package ve.ucab.crystalheist.net;

/**
 * El mensaje de red viola el protocolo: framing inválido, longitud por
 * encima del límite de 64 KB, o id de mensaje desconocido por el codec.
 *
 * <p>Se usa desde el spike de red de F0 y quedará como la excepción del
 * codec tipado de F2 (ver {@code docs/plan/04-red-y-servidor.md}).</p>
 */
public class ProtocolException extends Exception {

    private static final long serialVersionUID = 1L;

    public ProtocolException(String message) {
        super(message);
    }

    public ProtocolException(String message, Throwable cause) {
        super(message, cause);
    }
}
