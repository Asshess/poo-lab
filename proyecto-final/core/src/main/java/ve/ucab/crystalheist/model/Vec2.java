package ve.ucab.crystalheist.model;

/**
 * Vector 2D inmutable en unidades de casilla.
 */
public record Vec2(float x, float y) {

    public static final Vec2 ZERO = new Vec2(0, 0);

    public Vec2 plus(Vec2 o) {
        return new Vec2(x + o.x, y + o.y);
    }

    public Vec2 minus(Vec2 o) {
        return new Vec2(x - o.x, y - o.y);
    }

    public Vec2 times(float k) {
        return new Vec2(x * k, y * k);
    }

    public float length() {
        return (float) Math.sqrt(x * x + y * y);
    }

    public float distanceTo(Vec2 o) {
        return minus(o).length();
    }

    /**
     * Vector de longitud 1 (o {@link #ZERO} si el vector es cero): evita que
     * el movimiento diagonal sea más rápido que el cardinal.
     */
    public Vec2 normalized() {
        float len = length();
        return len == 0 ? ZERO : new Vec2(x / len, y / len);
    }
}
