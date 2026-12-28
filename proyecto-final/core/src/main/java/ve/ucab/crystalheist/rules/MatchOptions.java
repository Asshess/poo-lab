package ve.ucab.crystalheist.rules;

import ve.ucab.crystalheist.net.MapStyle;

/**
 * Opciones de una partida: qué mecánicas extra van encendidas, qué mutador se
 * juega y con qué estilo de mapa se genera (doc 16 §2). Es un valor inmutable
 * que <b>el servidor decide</b> y que viaja en {@code MatchStart} /
 * {@code RoomUpdate} para que el cliente solo lo muestre (regla de oro 1).
 *
 * <p>La semilla no vive aquí: {@code MatchStart} ya la transporta aparte (y la
 * sala la sortea por partida). Las opciones se eligen en el lobby (el
 * anfitrión) y se congelan al empezar la partida; {@link MatchRules#of(Mutator)}
 * deriva el balance a partir del mutador.</p>
 *
 * @param features interruptores M1-M9 (con {@link Features#NONE} el juego es
 *                 idéntico al PDF)
 * @param mutator mutador elegido ({@link Mutator#NONE} = reglas normales)
 * @param style estilo de generación del mapa
 */
public record MatchOptions(Features features, Mutator mutator, MapStyle style) {

    public MatchOptions {
        if (features == null) {
            throw new NullPointerException("features no puede ser null");
        }
        if (mutator == null) {
            throw new NullPointerException("mutator no puede ser null");
        }
        if (style == null) {
            throw new NullPointerException("style no puede ser null");
        }
    }
}