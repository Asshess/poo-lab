package ve.ucab.crystalheist.net;

/**
 * Modos de juego del enunciado (RF-01).
 *
 * <p>En F2 solo {@link #EXTRACCION} está jugable; {@link #SUPERVIVENCIA} se
 * puede elegir en el lobby pero la partida corre igual (decisión 11 de
 * {@code docs/PROMPT-F2.md}; se implementa en F3/F4).</p>
 */
public enum GameMode {

    /** Extracción: robar cristales y depositarlos en la propia zona (el producto). */
    EXTRACCION,
    /** Supervivencia: el modo del PDF (se implementa en F3/F4). */
    SUPERVIVENCIA;

    /**
     * Devuelve el modo que corresponde a un byte de red.
     *
     * @param code byte leído de la red
     * @return el modo, o {@code null} si no existe
     */
    public static GameMode fromCode(int code) {
        if (code < 0 || code >= values().length) {
            return null;
        }
        return values()[code];
    }
}
