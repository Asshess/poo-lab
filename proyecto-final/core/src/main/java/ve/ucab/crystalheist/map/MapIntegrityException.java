package ve.ucab.crystalheist.map;

/**
 * El mapa viola una regla de integridad (estructura o semántica): mal
 * formado, sin núcleo, sin spawn/zona de algún jugador, borde abierto o sin
 * conexión entre un spawn y su destino.
 */
public class MapIntegrityException extends Exception {

    private static final long serialVersionUID = 1L;

    public MapIntegrityException(String message) {
        super(message);
    }

    public MapIntegrityException(String message, Throwable cause) {
        super(message, cause);
    }
}
