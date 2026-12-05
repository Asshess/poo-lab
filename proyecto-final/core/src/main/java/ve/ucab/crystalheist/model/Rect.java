package ve.ucab.crystalheist.model;

/**
 * Rectángulo axis-aligned en unidades de casilla, con esquinas cerradas
 * (el borde cuenta como contenido).
 */
public record Rect(float x, float y, float width, float height) {

    /**
     * @return true si el punto está dentro del rectángulo (borde incluido)
     */
    public boolean contains(float px, float py) {
        return px >= x && px <= x + width && py >= y && py <= y + height;
    }

    /**
     * @return true si los rectángulos se tocan o se superponen
     */
    public boolean intersects(Rect o) {
        return x < o.x + o.width && x + width > o.x
                && y < o.y + o.height && y + height > o.y;
    }

    /** Centro del rectángulo. */
    public Vec2 center() {
        return new Vec2(x + width / 2f, y + height / 2f);
    }
}
