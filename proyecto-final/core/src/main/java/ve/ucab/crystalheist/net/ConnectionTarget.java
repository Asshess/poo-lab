package ve.ucab.crystalheist.net;

import java.util.Objects;

/**
 * Destino de una conexión del cliente (fase 5 de {@code docs/PROMPT-F2.md}):
 * el menú Online/LAN produce un {@code ConnectionTarget} y
 * {@code NetSession} se conecta a su host y puerto sin saber si habla con el
 * VPS o con la laptop de un anfitrión (doc 13 §4.1).
 *
 * <p>El modo es el que eligió el jugador: {@link Mode#PUBLIC} (el servidor
 * del equipo, valores de {@code client.properties}), {@link Mode#LOCAL}
 * ({@code localhost}, servidor embebido o local a mano) y {@link Mode#OTHER}
 * (otra IP o host escrito en el menú).</p>
 *
 * @param mode modo de conexión elegido
 * @param host nombre o IP del servidor (se recorta; no puede quedar vacío)
 * @param port puerto TCP (1–65535)
 */
public record ConnectionTarget(Mode mode, String host, int port) {

    /** Modos de conexión del menú Online/LAN. */
    public enum Mode {
        /** Servidor público del equipo (valores de {@code client.properties}). */
        PUBLIC,
        /** Servidor en la misma máquina ({@code localhost}). */
        LOCAL,
        /** Otro servidor escrito a mano (IP o nombre de host). */
        OTHER
    }

    /** Host por defecto del modo local ({@code LOCAL}). */
    public static final String LOCAL_HOST = "localhost";

    public ConnectionTarget {
        Objects.requireNonNull(mode, "mode no puede ser null");
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("host no puede estar vacío");
        }
        host = host.trim();
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("puerto inválido: " + port);
        }
    }

    /**
     * Destino del servidor público del equipo.
     *
     * @param host nombre o IP del servidor
     * @param port puerto TCP
     * @return el destino con modo {@link Mode#PUBLIC}
     */
    public static ConnectionTarget publicServer(String host, int port) {
        return new ConnectionTarget(Mode.PUBLIC, host, port);
    }

    /**
     * Destino local ({@code localhost}), p. ej. el servidor embebido de
     * "Alojar partida" o un servidor arrancado en esta misma PC.
     *
     * @param port puerto TCP
     * @return el destino con modo {@link Mode#LOCAL}
     */
    public static ConnectionTarget local(int port) {
        return new ConnectionTarget(Mode.LOCAL, LOCAL_HOST, port);
    }

    /**
     * Destino escrito a mano (LAN por IP manual u otro servidor).
     *
     * @param host IP o nombre de host
     * @param port puerto TCP
     * @return el destino con modo {@link Mode#OTHER}
     */
    public static ConnectionTarget other(String host, int port) {
        return new ConnectionTarget(Mode.OTHER, host, port);
    }

    /** @return true si el destino es local (modo {@link Mode#LOCAL}). */
    public boolean isLocal() {
        return mode == Mode.LOCAL;
    }
}
