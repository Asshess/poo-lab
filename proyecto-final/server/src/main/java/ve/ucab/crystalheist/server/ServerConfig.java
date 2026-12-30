package ve.ucab.crystalheist.server;

import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Límites y tiempos de red del servidor (regla dura 7 de
 * {@code docs/PROMPT-F2.md}: cero números mágicos de red fuera de aquí).
 *
 * <p>Origen de cada valor: decisiones 9 y 10 de {@code docs/PROMPT-F2.md}
 * (docs 04, 10 y 15). Los temporizadores se miden contra el {@code Clock}
 * inyectado en el servidor; nunca contra {@code System.currentTimeMillis()}
 * regado (regla de oro 4).</p>
 *
 * @param port puerto TCP de escucha (0 = elegir uno libre; 5555 es el
 *             provisional hasta la prueba del salón, decisiones.md)
 * @param password clave exigida en el {@code Hello} (vacía = sin clave)
 * @param maxTotalConnections tope de conexiones vivas del servidor (doc 10);
 *            al superarlas la conexión recibe {@code SERVIDOR_LLENO} y se cierra
 * @param maxConnectionsPerIp tope de conexiones por dirección IP (doc 10)
 * @param maxMessagesPerSecond límite de mensajes por segundo por conexión
 *            (doc 10): el exceso se ignora y se loguea, no se castiga
 * @param helloTimeoutMillis tiempo máximo para recibir el primer
 *            {@code Hello} (doc 15 §7)
 * @param idleTimeoutMillis tiempo máximo sin ningún mensaje del cliente
 *            antes de cerrar la conexión (doc 15 §7: {@code Ping} cada 2 s)
 * @param emptyRoomCloseMillis tiempo de sala vacía antes de cerrarla
 *            (decisión 9: 10 s; el código de sala se conserva al reabrir)
 * @param snapshotOutboxCapacity cola de salida por cliente: al llenarse se
 *            descarta el mensaje más viejo (los snapshots son la mayoría)
 * @param dormantTicks ticks que un héroe de jugador desconectado queda
 *            dormido antes de retirarse (decisión 8: 30 s a 30 Hz = 900)
 * @param countdownMillis duración de la cuenta regresiva 3-2-1 antes de
 *            empezar la partida (decisión 9)
 * @param maxRooms salas vivas simultáneas (F3 fase 7, doc 15 §3: 4 por
 *            defecto en el servidor online; el servidor LAN/embebido usa
 *            1 con {@link #lanConfig}). Con {@code maxRooms == 1} el
 *            {@link RoomManager} entra en modo sala única: sala pre-creada,
 *            entrada automática al {@code Hello} y re-apertura con el mismo
 *            código al vaciarse (decisión 9 de F2)
 * @param roomCreateCooldownMillis milisegundos entre creaciones de sala de
 *            una misma conexión (doc 15 §7: 1 cada 5 s; el exceso recibe
 *            {@code DEMASIADAS_SOLICITUDES})
 * @param inactiveRoomCloseMillis tiempo de una sala {@code OPEN} con jugadores
 *            pero <b>sin actividad</b> (nadie listo ni actuando) antes de
 *            cerrarla (F4 fase 4, doc 15 §3: 10 min). La actividad la reinicia
 *            cada comando de sala; una sala con partida en curso nunca se cierra
 *            por esta vía y la sala vacía ya cierra a los
 *            {@link #emptyRoomCloseMillis} (10 s) — este plazo no la pisa
 * @param devMode modo desarrollo (F4 fase 5, doc 16 §2): el servidor
 *            arrancó con {@code --dev} y lo anuncia en el {@code
 *            HelloAccepted}, así el anfitrión ve el panel de interruptores
 *            M1-M9 en el lobby. Sin él los jugadores solo ven mutador y
 *            estilo de mapa
 */
public record ServerConfig(
        int port,
        String password,
        int maxTotalConnections,
        int maxConnectionsPerIp,
        int maxMessagesPerSecond,
        long helloTimeoutMillis,
        long idleTimeoutMillis,
        long emptyRoomCloseMillis,
        int snapshotOutboxCapacity,
        int dormantTicks,
        long countdownMillis,
        int maxRooms,
        long roomCreateCooldownMillis,
        long inactiveRoomCloseMillis,
        boolean devMode) {

    /** Milisegundos por tick del game loop (30 Hz de {@link GameConfig}). */
    public static final double TICK_MILLIS = 1000.0 / GameConfig.TICK_RATE;

    /** Milisegundos entre snapshots (20 Hz de {@link GameConfig}). */
    public static final double SNAPSHOT_MILLIS = 1000.0 / GameConfig.SNAPSHOT_RATE;

    public ServerConfig {
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("puerto inválido: " + port);
        }
        if (password == null) {
            throw new NullPointerException("password no puede ser null");
        }
        if (maxTotalConnections < 1 || maxConnectionsPerIp < 1) {
            throw new IllegalArgumentException("los topes de conexiones deben ser >= 1");
        }
        if (maxMessagesPerSecond < 1) {
            throw new IllegalArgumentException("el límite de mensajes/s debe ser >= 1");
        }
        if (helloTimeoutMillis <= 0 || idleTimeoutMillis <= 0
                || emptyRoomCloseMillis <= 0) {
            throw new IllegalArgumentException("los timeouts deben ser > 0");
        }
        if (snapshotOutboxCapacity < 1) {
            throw new IllegalArgumentException("la cola de salida debe ser >= 1");
        }
        if (dormantTicks < 1 || countdownMillis <= 0) {
            throw new IllegalArgumentException("dormantTicks y countdownMillis deben ser > 0");
        }
        if (maxRooms < 1) {
            throw new IllegalArgumentException("maxRooms debe ser >= 1");
        }
        if (roomCreateCooldownMillis <= 0) {
            throw new IllegalArgumentException("roomCreateCooldownMillis debe ser > 0");
        }
        if (inactiveRoomCloseMillis <= 0) {
            throw new IllegalArgumentException("inactiveRoomCloseMillis debe ser > 0");
        }
    }

    /**
     * Configuración de red estándar del enunciado (decisiones 9 y 10):
     * servidor online con salas múltiples (F3 fase 7, doc 15 §3:
     * {@code maxRooms = 4}). El servidor LAN/embebido usa {@link
     * #lanConfig(int, String)}.
     */
    public static ServerConfig defaultConfig(int port, String password) {
        return new ServerConfig(port, password,
                16,                    // máx. conexiones totales (doc 10)
                6,                     // máx. conexiones por IP (doc 10)
                60,                    // máx. mensajes/s por conexión (doc 10)
                5_000,                 // Hello obligatorio en 5 s (doc 15 §7)
                10_000,                // cierre a los 10 s de inactividad (doc 15 §7)
                10_000,                // la sala vacía se cierra a los 10 s (decisión 9)
                64,                    // outbox por cliente
                900,                   // héroe dormido: 30 s a 30 Hz (decisión 8)
                3_000,                 // cuenta regresiva 3-2-1 (decisión 9)
                4,                     // salas simultáneas (doc 15 §3, F3 fase 7)
                5_000,                 // 1 creación de sala cada 5 s por conexión (15 §7)
                600_000,               // sala OPEN sin actividad: se cierra a los 10 min (15 §3)
                false);                // sin --dev: lobby sin panel de interruptores (16 §2)
    }

    /**
     * Copia de esta configuración con el modo desarrollo encendido o
     * apagado (F4 fase 5): {@code ServerMain} la usa con {@code --dev}
     * para que el {@code HelloAccepted} anuncie el panel de interruptores
     * del lobby (doc 16 §2).
     *
     * @param dev {@code true} para activar el modo desarrollo
     * @return una copia idéntica salvo {@code devMode}
     */
    public ServerConfig withDevMode(boolean dev) {
        return new ServerConfig(port(), password(),
                maxTotalConnections(), maxConnectionsPerIp(),
                maxMessagesPerSecond(), helloTimeoutMillis(),
                idleTimeoutMillis(), emptyRoomCloseMillis(),
                snapshotOutboxCapacity(), dormantTicks(),
                countdownMillis(), maxRooms(),
                roomCreateCooldownMillis(), inactiveRoomCloseMillis(),
                dev);
    }

    /**
     * Configuración del servidor LAN/embebido (F3 fase 7, doc 15 §5): la
     * misma que {@link #defaultConfig} pero con {@code maxRooms = 1} — una
     * sola sala pre-creada, sin menú de salas, "solo se entra".
     *
     * @param port puerto TCP de escucha (0 = elegir uno libre)
     * @param password clave exigida en el {@code Hello} (vacía = sin clave)
     * @return configuración de sala única
     */
    public static ServerConfig lanConfig(int port, String password) {
        ServerConfig base = defaultConfig(port, password);
        return new ServerConfig(base.port(), base.password(),
                base.maxTotalConnections(), base.maxConnectionsPerIp(),
                base.maxMessagesPerSecond(), base.helloTimeoutMillis(),
                base.idleTimeoutMillis(), base.emptyRoomCloseMillis(),
                base.snapshotOutboxCapacity(), base.dormantTicks(),
                base.countdownMillis(),
                1,                     // una sola sala (doc 15 §5)
                base.roomCreateCooldownMillis(),
                base.inactiveRoomCloseMillis(),
                base.devMode());
    }
}
