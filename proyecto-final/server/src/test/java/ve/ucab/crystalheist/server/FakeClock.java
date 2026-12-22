package ve.ucab.crystalheist.server;

import ve.ucab.crystalheist.util.Clock;

/** Reloj falso para tests: avanza solo cuando el test lo avanza. */
final class FakeClock implements Clock {

    private long now;

    FakeClock() {
        this(0);
    }

    FakeClock(long initialMillis) {
        this.now = initialMillis;
    }

    @Override
    public long millis() {
        return now;
    }

    void advance(long millis) {
        if (millis < 0) {
            throw new IllegalArgumentException("no se puede retroceder el reloj");
        }
        now += millis;
    }
}
