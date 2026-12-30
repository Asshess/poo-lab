package ve.ucab.crystalheist.net;

import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.Mutator;

/**
 * Opciones de la partida de F4: interruptores M1-M9 y mutador (doc 16 §2,
 * 15 §6). Solo el anfitrión puede enviarlo; quien no lo es recibe {@link
 * ErrorCode#NO_ERES_ANFITRION}. El estilo de mapa y el modo siguen viajando
 * en {@link ConfigureMatch}.
 *
 * <p>El servidor normaliza el mutador: con {@code mutators} apagado la
 * partida se juega con {@link Mutator#NONE} (la sala lo deja constancia en
 * el {@link RoomUpdate} que difunde). El panel de interruptores solo se
 * ofrece al anfitrión cuando el servidor arrancó con {@code --dev} (doc
 * 16 §2); sin {@code --dev} el anfitrión solo elige mutador y estilo.</p>
 *
 * @param features interruptores M1-M9 (no nulos)
 * @param mutator mutador elegido (no nulo; {@link Mutator#NONE} = reglas
 *                 normales)
 */
public record SetMatchOptions(Features features, Mutator mutator) implements Message {

    public SetMatchOptions {
        if (features == null) {
            throw new NullPointerException("features no puede ser null");
        }
        if (mutator == null) {
            throw new NullPointerException("mutator no puede ser null");
        }
    }

    /** Tipo de mensaje: {@link MessageType#SET_MATCH_OPTIONS}. */
    @Override
    public MessageType type() {
        return MessageType.SET_MATCH_OPTIONS;
    }
}