package ve.ucab.crystalheist.rules;

/**
 * Títulos de cierre de partida (F4 M8, doc 16 §M8): uno por jugador, en la
 * categoría donde más destaca. El {@link #code()} es el que viaja por la red
 * en {@code GameEventMsg.Award.titleCode} (orden de la tabla del doc 16
 * §M8); el servidor lo calcula con {@link AwardsComputer} y el cliente lo
 * pinta con {@link #displayName()}.
 *
 * <p>El orden de las constantes <b>es</b> el orden de la tabla del doc:
 * moverlas es un cambio de protocolo (bajaría {@code Protocol.VERSION}).</p>
 */
public enum AwardTitle {

    /** El Codicioso: más unidades de peso cargadas a la vez. */
    CODICIOSO(0, "El Codicioso"),
    /** El Fantasma: más tiempo con Camuflaje (desempate: menos guardias). */
    FANTASMA(1, "El Fantasma"),
    /** El Demoledor: más bloques destruidos. */
    DEMOLEDEDOR(2, "El Demoledor"),
    /** El Artificiero: más daño con trampas (y barriles, M6). */
    ARTIFICIERO(3, "El Artificiero"),
    /** El Cebo: más guardias atraídos hacia él. */
    CEBO(4, "El Cebo"),
    /** El Superviviente: menos muertes. */
    SUPERVIVIENTE(5, "El Superviviente");

    private final int code;
    private final String displayName;

    AwardTitle(int code, String displayName) {
        this.code = code;
        this.displayName = displayName;
    }

    /** @return el código de red ({@code GameEventMsg.Award.titleCode}). */
    public int code() {
        return code;
    }

    /** @return el nombre visible en la pantalla de fin (doc 16 §M8). */
    public String displayName() {
        return displayName;
    }

    /**
     * @param code código de red
     * @return el título, o {@code null} si no existe (código desconocido)
     */
    public static AwardTitle fromCode(int code) {
        for (AwardTitle title : values()) {
            if (title.code == code) {
                return title;
            }
        }
        return null;
    }
}