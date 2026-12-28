package ve.ucab.crystalheist.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.net.MapStyle;

/**
 * Tests de {@link MatchOptions} (F4 fase 5, doc 16 §2): el valor inmutable que
 * el servidor decide y el cliente solo muestra. La fábrica rechaza componentes
 * nulos (un record de valor con referencias no puede quedar a medias).
 */
class MatchOptionsTest {

    @Test
    void conservaSusComponentes() {
        MatchOptions opciones =
                new MatchOptions(Features.DEFAULT, Mutator.TURBO, MapStyle.ABIERTO);
        assertEquals(Features.DEFAULT, opciones.features());
        assertEquals(Mutator.TURBO, opciones.mutator());
        assertEquals(MapStyle.ABIERTO, opciones.style());
    }

    @Test
    void rechazaFeaturesNulo() {
        assertThrows(NullPointerException.class,
                () -> new MatchOptions(null, Mutator.NONE, MapStyle.LABERINTO));
    }

    @Test
    void rechazaMutadorNulo() {
        assertThrows(NullPointerException.class,
                () -> new MatchOptions(Features.NONE, null, MapStyle.LABERINTO));
    }

    @Test
    void rechazaStyleNulo() {
        assertThrows(NullPointerException.class,
                () -> new MatchOptions(Features.NONE, Mutator.NONE, null));
    }
}