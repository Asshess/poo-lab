package ve.ucab.crystalheist.server;

/**
 * Game loop de la partida (esqueleto del doc 04 §3): ticks fijos a 30 Hz
 * con acumulador y snapshots a 20 Hz desacoplados de los ticks.
 *
 * <p>No es un hilo: la sala lo llama con {@link #advance(long)} desde su
 * único hilo, con el tiempo del reloj inyectado (regla dura 4 de
 * {@code docs/PROMPT-F2.md}). En producción el hilo de la sala lo invoca
 * contra el reloj de sistema; en tests el tiempo avanza a voluntad, sin
 * {@code Thread.sleep}.</p>
 *
 * <p>El acumulador absorbe las variaciones del tempo real: si una
 * iteración tarda más, se ejecutan los ticks pendientes. Para evitar la
 * espiral de muerte (el servidor persiguiendo el reloj y consumiendo CPU)
 * el atraso se limita a {@link #MAX_CATCHUP_MILLIS}: lo que excede se
 * descarta.</p>
 */
public final class GameLoop {

    /** Atraso máximo que el acumulador persigue (100 ms ≈ 3 ticks). */
    private static final long MAX_CATCHUP_MILLIS = 100;

    private final MatchSession session;
    private double accumulatorMillis;
    private long lastNow = -1;
    private long lastSnapshotAt = -1;

    /**
     * @param session partida que avanza: el loop invoca su {@code tick()}
     *                (30 Hz) y su {@code broadcastSnapshot()} (20 Hz)
     */
    public GameLoop(MatchSession session) {
        this.session = session;
    }

    /**
     * Avanza la simulación hasta el instante dado: ejecuta los ticks fijos
     * que caben en el tiempo transcurrido y, si venció, emite un snapshot
     * (20 Hz).
     *
     * @param nowMillis tiempo del reloj inyectado
     */
    public void advance(long nowMillis) {
        if (lastNow < 0) {
            lastNow = nowMillis;
        }
        long elapsed = nowMillis - lastNow;
        lastNow = nowMillis;
        if (elapsed < 0) {
            elapsed = 0;
        }
        if (elapsed > MAX_CATCHUP_MILLIS) {
            elapsed = MAX_CATCHUP_MILLIS;
        }
        accumulatorMillis += elapsed;
        while (accumulatorMillis >= ServerConfig.TICK_MILLIS) {
            session.tick();
            accumulatorMillis -= ServerConfig.TICK_MILLIS;
        }
        if (lastSnapshotAt < 0 || nowMillis - lastSnapshotAt >= ServerConfig.SNAPSHOT_MILLIS) {
            lastSnapshotAt = nowMillis;
            session.broadcastSnapshot();
        }
    }

    /** @return el tick actual de la simulación (lo usan los tests). */
    public long tickCount() {
        return session.world().tickCount();
    }
}
