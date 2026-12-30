package ve.ucab.crystalheist.net;

import ve.ucab.crystalheist.hero.HeroClass;

/**
 * Elegir clase en el lobby (RF-04). Solo tiene sentido con la sala en
 * {@link RoomState#OPEN}; el servidor rechaza lo demás con
 * {@link ErrorCode#SALA_EN_PARTIDA}.
 *
 * @param heroClass clase elegida
 */
public record ChooseClass(HeroClass heroClass) implements Message {

    public ChooseClass {
        if (heroClass == null) {
            throw new NullPointerException("heroClass no puede ser null");
        }
    }

    /** Tipo de mensaje: {@link MessageType#CHOOSE_CLASS}. */
    @Override
    public MessageType type() {
        return MessageType.CHOOSE_CLASS;
    }
}
