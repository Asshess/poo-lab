package ve.ucab.crystalheist.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests de {@link HelloValidator} (doc 15 §7): cada regla tiene un caso que
 * la cumple y otro que la viola. La validación es pura: sin sockets.
 */
class HelloValidatorTest {

    private static HelloValidator.Result validar(String nombre, String clave, String claveEsperada) {
        return HelloValidator.validate(
                new Hello(Protocol.VERSION, nombre, clave), claveEsperada);
    }

    // Caso que cumple: nombre válido simple.

    @Test
    void nombreValidoSeAcepta() {
        HelloValidator.Result r = validar("Ana", "", "");
        assertTrue(r.accepted());
        assertNull(r.error());
        assertEquals("Ana", r.name());
    }

    // Caso que cumple: el nombre se recorta antes de validarlo.

    @Test
    void elNombreSeRecorta() {
        HelloValidator.Result r = validar("   Ana   ", "", "");
        assertTrue(r.accepted());
        assertEquals("Ana", r.name());
    }

    // Caso que cumple: todas las clases de caracteres permitidas.

    @Test
    void letrasNumerosEspacioGuionYUnderscoreSeAceptan() {
        HelloValidator.Result r = validar("Ana_L-3 ñ", "", "");
        assertTrue(r.accepted());
        assertEquals("Ana_L-3 ñ", r.name());
    }

    // Caso que cumple: la clave coincide con la del servidor.

    @Test
    void claveCorrectaSeAcepta() {
        HelloValidator.Result r = validar("Ana", "secreta", "secreta");
        assertTrue(r.accepted());
    }

    // Caso que viola: versión incompatible manda sobre todo lo demás.

    @Test
    void versionIncorrectaSeRechazaPrimero() {
        Hello hello = new Hello(Protocol.VERSION - 1, "Ana", "otra-clave");
        HelloValidator.Result r = HelloValidator.validate(hello, "secreta");
        assertFalse(r.accepted());
        assertEquals(ErrorCode.VERSION_INCOMPATIBLE, r.error());
    }

    // Caso que viola: clave incorrecta (versión correcta).

    @Test
    void claveIncorrectaSeRechaza() {
        HelloValidator.Result r = validar("Ana", "otra", "secreta");
        assertFalse(r.accepted());
        assertEquals(ErrorCode.CLAVE_INCORRECTA, r.error());
    }

    // Caso que viola: nombre vacío (solo espacios).

    @Test
    void nombreVacioSeRechaza() {
        HelloValidator.Result r = validar("   ", "", "");
        assertFalse(r.accepted());
        assertEquals(ErrorCode.NOMBRE_INVALIDO, r.error());
    }

    // Caso que viola: nombre de 17 caracteres.

    @Test
    void nombreDeDiecisieteCaracteresSeRechaza() {
        HelloValidator.Result r = validar("A".repeat(17), "", "");
        assertFalse(r.accepted());
        assertEquals(ErrorCode.NOMBRE_INVALIDO, r.error());
    }

    // Caso que cumple: nombre de 16 caracteres (el tope).

    @Test
    void nombreDieciseisCaracteresSeAcepta() {
        HelloValidator.Result r = validar("A".repeat(16), "", "");
        assertTrue(r.accepted());
    }

    // Caso que viola: carácter de control en medio del nombre.

    @Test
    void caracterDeControlSeRechaza() {
        HelloValidator.Result r = validar("An\u0000a", "", "");
        assertFalse(r.accepted());
        assertEquals(ErrorCode.NOMBRE_INVALIDO, r.error());
    }

    // Caso que viola: carácter sin permiso (símbolo).

    @Test
    void simboloSinPermisoSeRechaza() {
        HelloValidator.Result r = validar("Ana!", "", "");
        assertFalse(r.accepted());
        assertEquals(ErrorCode.NOMBRE_INVALIDO, r.error());
    }
}
