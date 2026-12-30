package ve.ucab.crystalheist.net;

import ve.ucab.crystalheist.model.Direction;

/**
 * Activación de la habilidad especial (RF-06).
 *
 * <p>La dirección es opcional: el embestida del Tanque y el muro del
 * Saboteador la necesitan; el disparo perforante del Tirador no.
 * {@code null} = sin dirección.</p>
 *
 * @param direction dirección de la habilidad, o {@code null}
 */
public record AbilityIntent(Direction direction) implements Message {

    /** Tipo de mensaje: {@link MessageType#ABILITY_INTENT}. */
    @Override
    public MessageType type() {
        return MessageType.ABILITY_INTENT;
    }
}
