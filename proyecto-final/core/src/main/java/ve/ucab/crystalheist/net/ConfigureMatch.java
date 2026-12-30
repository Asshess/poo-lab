package ve.ucab.crystalheist.net;

/**
 * Opciones de la partida: estilo de mapa y modo.
 *
 * <p>Solo el anfitrión puede enviarlo (doc 15 §7); quien no lo es recibe
 * {@link ErrorCode#NO_ERES_ANFITRION}.</p>
 *
 * @param mapStyle estilo de generación del mapa
 * @param mode modo de la partida
 */
public record ConfigureMatch(MapStyle mapStyle, GameMode mode) implements Message {

    public ConfigureMatch {
        if (mapStyle == null) {
            throw new NullPointerException("mapStyle no puede ser null");
        }
        if (mode == null) {
            throw new NullPointerException("mode no puede ser null");
        }
    }

    /** Tipo de mensaje: {@link MessageType#CONFIGURE_MATCH}. */
    @Override
    public MessageType type() {
        return MessageType.CONFIGURE_MATCH;
    }
}
