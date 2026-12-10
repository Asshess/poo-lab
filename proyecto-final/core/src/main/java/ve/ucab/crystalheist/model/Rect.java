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

    /**
     * @return true si el segmento de (x0,y0) a (x1,y1) toca o cruza el
     *         rectángulo (colisión por barrido de proyectiles). Método de
     *         los intervalos (slab) en coordenadas paramétricas t ∈ [0,1].
     */
    public boolean intersectsSegment(float x0, float y0, float x1, float y1) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float tmin = 0f;
        float tmax = 1f;
        if (Math.abs(dx) < 1e-8f) {
            if (x0 < x || x0 > x + width) {
                return false;
            }
        } else {
            float inv = 1f / dx;
            float t1 = (this.x - x0) * inv;
            float t2 = (this.x + width - x0) * inv;
            if (t1 > t2) {
                float tmp = t1;
                t1 = t2;
                t2 = tmp;
            }
            tmin = Math.max(tmin, t1);
            tmax = Math.min(tmax, t2);
            if (tmin > tmax) {
                return false;
            }
        }
        if (Math.abs(dy) < 1e-8f) {
            if (y0 < y || y0 > y + height) {
                return false;
            }
        } else {
            float inv = 1f / dy;
            float t1 = (this.y - y0) * inv;
            float t2 = (this.y + height - y0) * inv;
            if (t1 > t2) {
                float tmp = t1;
                t1 = t2;
                t2 = tmp;
            }
            tmin = Math.max(tmin, t1);
            tmax = Math.min(tmax, t2);
        }
        return tmin <= tmax;
    }

    /** Centro del rectángulo. */
    public Vec2 center() {
        return new Vec2(x + width / 2f, y + height / 2f);
    }
}
