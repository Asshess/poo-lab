package ve.ucab.crystalheist.client;

/**
 * Cámara del cliente: sigue al héroe local y se recorta a los bordes del
 * mapa (decisión 10 de {@code docs/PROMPT-F1.md}: ventana 768×448, mapa
 * 992×608 lógicos). Es pura (sin libGDX) para poder probarla sin GL.
 *
 * <p>Si el mundo es más pequeño que la vista en un eje, se centra en ese
 * eje (la cámara queda negativa: la vista lo traduce a desplazar el mundo,
 * no la cámara).</p>
 */
public final class CameraController {

    private float x;
    private float y;

    /**
     * Reencuadra la cámara para centrar al héroe, recortada al mapa.
     *
     * @param heroX posición X del héroe en píxeles lógicos
     * @param heroY posición Y del héroe en píxeles lógicos
     * @param worldW ancho del mapa en píxeles
     * @param worldH alto del mapa en píxeles
     * @param viewW ancho de la ventana
     * @param viewH alto de la ventana
     */
    public void follow(float heroX, float heroY, float worldW, float worldH,
            float viewW, float viewH) {
        this.x = clamp(heroX - viewW / 2f, 0f, Math.max(0f, worldW - viewW));
        if (worldW < viewW) {
            x = (worldW - viewW) / 2f;
        }
        this.y = clamp(heroY - viewH / 2f, 0f, Math.max(0f, worldH - viewH));
        if (worldH < viewH) {
            y = (worldH - viewH) / 2f;
        }
    }

    /** @return desplazamiento X de la cámara en píxeles. */
    public float x() {
        return x;
    }

    /** @return desplazamiento Y de la cámara en píxeles. */
    public float y() {
        return y;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
