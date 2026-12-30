package ve.ucab.crystalheist.net;

import ve.ucab.crystalheist.model.Direction;

/**
 * Disparo primario en una dirección (RF-06). El servidor valida cadencia y
 * genera el proyectil.
 *
 * @param direction dirección de la mira (en el modo obligatorio, cardinal)
 */
public record ShootIntent(Direction direction) implements Message {

    public ShootIntent {
        if (direction == null) {
            throw new NullPointerException("direction no puede ser null");
        }
    }

    /** Tipo de mensaje: {@link MessageType#SHOOT_INTENT}. */
    @Override
    public MessageType type() {
        return MessageType.SHOOT_INTENT;
    }
}
