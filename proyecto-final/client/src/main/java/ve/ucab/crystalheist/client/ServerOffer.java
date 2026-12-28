package ve.ucab.crystalheist.client;

import java.net.InetAddress;
import java.util.Optional;

/**
 * Una partida descubierta en la LAN por el protocolo UDP de
 * {@code docs/plan/13-modo-lan-y-online.md} §4.4 (F4 fase 4).
 *
 * <p>El anfitrión responde a un {@code DISCOVER} con un {@code OFFER} de texto
 * plano, campos separados por {@code |} (no necesita la jerarquía {@code
 * Message} del TCP):</p>
 *
 * <pre>CRYSTALHEIST|OFFER|1|Ana|5555|1|3</pre>
 *
 * <p>donde {@code Ana} es el nombre del anfitrión, {@code 5555} el puerto TCP
 * de juego, {@code 1} los jugadores actuales y {@code 3} el máximo. La
 * dirección IP de quien pregunta sale del paquete UDP ({@code from}), no del
 * mensaje: es a donde se conecta el cliente.</p>
 *
 * <p>Clase <b>pura</b> (sin libGDX ni sockets): el parseo y la construcción
 * del mensaje se testean sin red. {@link LanDiscovery} hace el broadcast y
 * {@link LanResponder} responde; ambos usan esta clase para el formato.</p>
 *
 * @param address    IP de origen del paquete UDP (a donde conectar por TCP)
 * @param hostName   nombre del anfitrión (para mostrar; puede venir de red)
 * @param tcpPort    puerto TCP de juego del anfitrión
 * @param players    jugadores actuales anunciados
 * @param maxPlayers máximo de jugadores anunciados
 */
public record ServerOffer(
        InetAddress address,
        String hostName,
        int tcpPort,
        int players,
        int maxPlayers) {

    /** Índice del campo {@code OFFER} tras el prefijo y la versión. */
    private static final int FIELD_OFFER = 1;
    /** Número mínimo de campos de un OFFER válido. */
    private static final int MIN_FIELDS = 7;

    public ServerOffer {
        if (address == null) {
            throw new NullPointerException("address no puede ser null");
        }
        if (hostName == null) {
            throw new NullPointerException("hostName no puede ser null");
        }
        if (tcpPort < 0 || tcpPort > 65535) {
            throw new IllegalArgumentException("puerto TCP inválido: " + tcpPort);
        }
        if (players < 0 || maxPlayers < 0) {
            throw new IllegalArgumentException("jugadores no pueden ser negativos");
        }
    }

    /**
     * Parsea un {@code OFFER} recibido por UDP. <b>Nunca lanza</b> por un
     * paquete raro de la red (doc 13 §4.4): si el mensaje no empieza por
     * {@code CRYSTALHEIST}, no es un OFFER, la versión no casa o algún campo
     * numérico falta o está corrupto, devuelve {@link Optional#empty()}.
     *
     * @param message texto del paquete UDP
     * @param from    dirección de origen del paquete (la IP a conectar)
     * @return la oferta parseada, o vacía si el mensaje no es un OFFER válido
     */
    public static Optional<ServerOffer> parse(String message, InetAddress from) {
        if (message == null || from == null) {
            return Optional.empty();
        }
        String[] parts = message.split("\\|", -1);
        if (parts.length < MIN_FIELDS) {
            return Optional.empty();
        }
        if (!LanDiscovery.PREFIX.equals(parts[0]) || !"OFFER".equals(parts[FIELD_OFFER])) {
            return Optional.empty();
        }
        if (!String.valueOf(LanDiscovery.VERSION).equals(parts[2])) {
            return Optional.empty();
        }
        String hostName = parts[3];
        if (hostName.isEmpty()) {
            return Optional.empty();
        }
        Integer tcpPort = parseIntOrEmpty(parts[4]);
        Integer players = parseIntOrEmpty(parts[5]);
        Integer maxPlayers = parseIntOrEmpty(parts[6]);
        if (tcpPort == null || players == null || maxPlayers == null) {
            return Optional.empty();
        }
        if (tcpPort < 0 || tcpPort > 65535 || players < 0 || maxPlayers < 0) {
            return Optional.empty();
        }
        return Optional.of(new ServerOffer(from, hostName, tcpPort, players, maxPlayers));
    }

    /**
     * Construye el mensaje {@code OFFER} que el anfitrión responde (doc 13
     * §4.4). Lo usa {@link LanResponder}.
     *
     * @param hostName   nombre del anfitrión
     * @param tcpPort    puerto TCP de juego
     * @param players    jugadores actuales
     * @param maxPlayers máximo de jugadores
     * @return el texto del OFFER, sin el salto de línea ni el destino
     */
    public static String buildOffer(String hostName, int tcpPort, int players, int maxPlayers) {
        return LanDiscovery.PREFIX + "|OFFER|" + LanDiscovery.VERSION + "|" + hostName
                + "|" + tcpPort + "|" + players + "|" + maxPlayers;
    }

    /**
     * {@code Integer} del campo, o {@code null} si no es un entero válido. Los
     * argumentos vienen de {@code split(..., -1)}, que nunca devuelve elementos
     * {@code null} (cadena vacía como máximo), así que basta atrapar
     * {@link NumberFormatException} (capturar {@code NullPointerException}
     * taparía un bug real).
     */
    private static Integer parseIntOrEmpty(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}