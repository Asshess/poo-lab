package ve.ucab.crystalheist.net;

/**
 * Estado visible de un héroe dentro de un {@link Snapshot}.
 *
 * <ul>
 *   <li>{@link #ACTIVE} juega normalmente</li>
 *   <li>{@link #DORMANT} desconectado: congelado (se pinta translúcido)
 *       durante el plazo de reanudación y luego sale (doc 04 §7)</li>
 *   <li>{@link #DEAD} sin vida: congelado hasta respawn (F3)</li>
 * </ul>
 */
public enum HeroState {

    ACTIVE,
    DORMANT,
    DEAD;

    /**
     * Devuelve el estado que corresponde a un byte de red.
     *
     * @param code byte leído de la red
     * @return el estado, o {@code null} si no existe
     */
    public static HeroState fromCode(int code) {
        if (code < 0 || code >= values().length) {
            return null;
        }
        return values()[code];
    }
}
