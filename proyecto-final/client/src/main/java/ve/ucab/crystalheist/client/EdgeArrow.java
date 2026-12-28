package ve.ucab.crystalheist.client;

/**
 * Flecha de borde de pantalla (F4 fase 3, A3 de {@code 07}): indica la
 * dirección hacia un objetivo que está fuera de la pantalla (la Zona de
 * Escape del jugador local). La lógica de dirección es <b>reutilizable</b>:
 * la comparte M4 «líder marcado» (F4 fase 7), que apunta hacia el líder.
 *
 * <p>Puro (sin libGDX): dado el origen (héroe, en píxeles de pantalla) y el
 * objetivo (en píxeles de pantalla), decide si hace falta la flecha (el
 * objetivo está fuera de la pantalla), dónde se coloca (el rayo origen→
 * objetivo sale del rectángulo de pantalla insetado por el margen) y con
 * qué ángulo apunta. Las vistas dibujan un sprite delgado rotado a ese
 * ángulo en la posición devuelta.</p>
 *
 * <p>Convención de ángulos: {@code atan2(dy, dx)} en grados, en el espacio
 * de píxeles de la vista (Y de libGDX, hacia arriba): 0° = derecha,
 * 90° = arriba, ±180° = izquierda, −90° = abajo. Rango {@code [-180, 180]}.</p>
 */
public final class EdgeArrow {

    private EdgeArrow() {
        // clase de utilidades puras: no se instanciana
    }

    /**
     * Resultado de colocar la flecha.
     *
     * @param visible  si el objetivo está fuera de la pantalla y hay que
     *                 dibujar la flecha
     * @param x        X (píxeles) donde dibujar la flecha, insetado por el margen
     * @param y        Y (píxeles, Y-up de libGDX) donde dibujar la flecha
     * @param angleDeg ángulo hacia el objetivo en {@code [-180, 180]}
     */
    public record Placement(boolean visible, float x, float y, float angleDeg) {
    }

    /**
     * Coloca la flecha hacia un objetivo. Si el objetivo cae dentro de la
     * pantalla, no hay flecha ({@link Placement#visible()}); si no, el rayo
     * del origen al objetivo se prolonga hasta salir del rectángulo de
     * pantalla insetado por {@code margin}, y la flecha se dibuja ahí apuntando
     * hacia el objetivo.
     *
     * @param srcX    X del origen (héroe) en píxeles de pantalla
     * @param srcY    Y del origen en píxeles (Y-up)
     * @param tgtX    X del objetivo en píxeles de pantalla
     * @param tgtY    Y del objetivo en píxeles (Y-up)
     * @param screenW ancho de la ventana en píxeles
     * @param screenH alto de la ventana en píxeles
     * @param margin  margen (píxeles) para insetar la flecha desde el borde
     * @return la colocación de la flecha
     */
    public static Placement forTarget(float srcX, float srcY, float tgtX, float tgtY,
            float screenW, float screenH, float margin) {
        boolean onScreen = tgtX >= 0f && tgtX <= screenW && tgtY >= 0f && tgtY <= screenH;
        if (onScreen) {
            return new Placement(false, 0f, 0f, 0f);
        }
        float dx = tgtX - srcX;
        float dy = tgtY - srcY;
        float angle = (float) Math.toDegrees(Math.atan2(dy, dx));

        // el rayo src + t·(dx, dy) sale del rectángulo [margin, W-margin]×[margin, H-margin]
        float t = Float.MAX_VALUE;
        if (dx > 1e-6f) {
            t = Math.min(t, (screenW - margin - srcX) / dx);
        } else if (dx < -1e-6f) {
            t = Math.min(t, (margin - srcX) / dx);
        }
        if (dy > 1e-6f) {
            t = Math.min(t, (screenH - margin - srcY) / dy);
        } else if (dy < -1e-6f) {
            t = Math.min(t, (margin - srcY) / dy);
        }
        if (t == Float.MAX_VALUE || t < 0f) {
            t = 0f; // origen ya fuera: se queda donde está (el clamp lo inseta)
        }
        float x = clamp(srcX + t * dx, margin, screenW - margin);
        float y = clamp(srcY + t * dy, margin, screenH - margin);
        return new Placement(true, x, y, angle);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}