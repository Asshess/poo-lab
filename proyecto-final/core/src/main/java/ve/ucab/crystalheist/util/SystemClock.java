package ve.ucab.crystalheist.util;

/** Reloj de tiempo de pared real ({@link System#currentTimeMillis()}). */
public final class SystemClock implements Clock {

    @Override
    public long millis() {
        return System.currentTimeMillis();
    }
}
