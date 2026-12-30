package ve.ucab.crystalheist.server;

import java.util.ArrayDeque;
import ve.ucab.crystalheist.util.Clock;

/**
 * Límite de mensajes por segundo por conexión (doc 10, decisión 10):
 * ventana deslizante de 1 s sobre el reloj inyectado. El exceso se ignora
 * y se loguea, no se castiga: la conexión sigue viva.
 *
 * <p>Se usa en el hilo lector de cada {@code ClientSession}; no es thread-safe
 * (lo toca un único hilo). Determinista con reloj inyectado: los tests
 * avanzan el reloj a voluntad, sin {@code Thread.sleep}.</p>
 */
public final class MessageRateLimiter {

    private final Clock clock;
    private final int limitPerSecond;
    private final ArrayDeque<Long> timestamps = new ArrayDeque<>();

    /**
     * @param clock reloj inyectado (determinismo, regla 4)
     * @param limitPerSecond máximo de mensajes por ventana deslizante de 1 s (&ge; 1)
     */
    public MessageRateLimiter(Clock clock, int limitPerSecond) {
        if (limitPerSecond < 1) {
            throw new IllegalArgumentException("el límite debe ser >= 1: " + limitPerSecond);
        }
        this.clock = clock;
        this.limitPerSecond = limitPerSecond;
    }

    /**
     * Registra un mensaje recibido.
     *
     * @return true si el mensaje está dentro del límite (y queda registrado);
     *         false si excede el límite (no se registra)
     */
    public boolean accept() {
        long now = clock.millis();
        while (!timestamps.isEmpty() && now - timestamps.peekFirst() >= 1000) {
            timestamps.pollFirst();
        }
        if (timestamps.size() >= limitPerSecond) {
            return false;
        }
        timestamps.addLast(now);
        return true;
    }

    /** @return cuántos mensajes quedan registrados en la ventana actual. */
    public int pending() {
        long now = clock.millis();
        while (!timestamps.isEmpty() && now - timestamps.peekFirst() >= 1000) {
            timestamps.pollFirst();
        }
        return timestamps.size();
    }
}
