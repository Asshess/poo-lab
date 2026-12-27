package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.net.MapStyle;
import ve.ucab.crystalheist.net.RoomInfo;
import ve.ucab.crystalheist.net.RoomState;
import ve.ucab.crystalheist.net.RoomVisibility;

/**
 * Tests de {@link RoomMenuForm} (F3 fase 7): navegación del menú de salas,
 * alternancia de visibilidad, campo de código (mayúsculas, máximo 4) y
 * selección en la lista de públicas. Lógica pura, sin libGDX.
 */
class RoomMenuFormTest {

    private static RoomInfo sala(String code, int players, RoomState state) {
        return new RoomInfo(code, players, 3, MapStyle.LABERINTO, state);
    }

    @Test
    void empiezaEnPartidaRapidaConVisibilidadPublica() {
        RoomMenuForm form = new RoomMenuForm();
        assertEquals(RoomMenuForm.Field.QUICK_PLAY, form.field());
        assertEquals(RoomVisibility.PUBLIC, form.createVisibility());
        assertEquals("", form.codeInput());
        assertTrue(form.publicRooms().isEmpty());
    }

    @Test
    void moveFieldDaLaVueltaEnAmbosSentidos() {
        RoomMenuForm form = new RoomMenuForm();
        form.moveField(1);
        assertEquals(RoomMenuForm.Field.CREATE_ROOM, form.field());
        form.moveField(1);
        assertEquals(RoomMenuForm.Field.JOIN_ROOM, form.field());
        form.moveField(1);
        assertEquals(RoomMenuForm.Field.PUBLIC_LIST, form.field());
        form.moveField(1); // da la vuelta al principio
        assertEquals(RoomMenuForm.Field.QUICK_PLAY, form.field());
        form.moveField(-1); // y hacia atrás
        assertEquals(RoomMenuForm.Field.PUBLIC_LIST, form.field());
    }

    @Test
    void toggleCreaEntrePublicaYPrivada() {
        RoomMenuForm form = new RoomMenuForm();
        form.toggleCreateVisibility();
        assertEquals(RoomVisibility.PRIVATE, form.createVisibility());
        form.toggleCreateVisibility();
        assertEquals(RoomVisibility.PUBLIC, form.createVisibility());
        assertEquals("PRIVADA", RoomMenuForm.visibilityLabel(RoomVisibility.PRIVATE));
        assertEquals("PÚBLICA", RoomMenuForm.visibilityLabel(RoomVisibility.PUBLIC));
    }

    @Test
    void elCodigoAceptaHastaCuatroCaracteresEnMayuscula() {
        RoomMenuForm form = new RoomMenuForm();
        assertTrue(form.typeCodeChar('k'));
        assertTrue(form.typeCodeChar('q'));
        assertTrue(form.typeCodeChar('t'));
        assertTrue(form.typeCodeChar('r'));
        assertEquals("KQTR", form.codeInput(), "se mayusculiza");
        // Caso que viola el tope: el quinto carácter no entra.
        assertFalse(form.typeCodeChar('x'), "máximo 4 letras");
        assertEquals("KQTR", form.codeInput());
        assertTrue(form.canSubmitCode());
    }

    @Test
    void elCodigoRechazaCaracteresNoAlfphanumericos() {
        RoomMenuForm form = new RoomMenuForm();
        assertFalse(form.typeCodeChar(' '));
        assertFalse(form.typeCodeChar('#'));
        assertFalse(form.typeCodeChar('-'));
        assertEquals("", form.codeInput());
        // Cualquier letra o dígito se acepta (en mayúscula); el servidor es
        // quien rechaza los códigos fuera del alfabeto (SALA_NO_EXISTE).
        assertTrue(form.typeCodeChar('ñ'));
        assertEquals("Ñ", form.codeInput());
        form.clearCode();
        assertTrue(form.typeCodeChar('7'), "los dígitos sí se aceptan");
        assertEquals("7", form.codeInput());
    }

    @Test
    void backspaceYClearVicianElCodigo() {
        RoomMenuForm form = new RoomMenuForm();
        form.typeCodeChar('a');
        form.typeCodeChar('b');
        form.backspaceCode();
        assertEquals("A", form.codeInput());
        form.backspaceCode();
        assertEquals("", form.codeInput());
        form.backspaceCode(); // no hay más: no lanza
        assertEquals("", form.codeInput());
        form.typeCodeChar('z');
        form.clearCode();
        assertEquals("", form.codeInput());
        assertFalse(form.canSubmitCode());
    }

    @Test
    void canSubmitCodeExigeCuatroLetras() {
        RoomMenuForm form = new RoomMenuForm();
        assertFalse(form.canSubmitCode());
        form.typeCodeChar('a');
        form.typeCodeChar('b');
        form.typeCodeChar('c');
        assertFalse(form.canSubmitCode(), "faltan letras");
        form.typeCodeChar('d');
        assertTrue(form.canSubmitCode());
    }

    @Test
    void laListaDePublicasSincronizaYCortaElCursor() {
        RoomMenuForm form = new RoomMenuForm();
        form.setPublicRooms(List.of(sala("AAAA", 1, RoomState.OPEN),
                sala("BBBB", 2, RoomState.OPEN)));
        assertEquals(2, form.publicRooms().size());
        assertEquals(0, form.listCursor());
        form.moveListCursor(1);
        assertEquals(1, form.listCursor());
        // Si la lista se acorta por debajo del cursor, se reajusta.
        form.setPublicRooms(List.of(sala("CCCC", 0, RoomState.OPEN)));
        assertEquals(0, form.listCursor(), "el cursor se reajusta al acortarse la lista");
        form.setPublicRooms(List.of());
        assertEquals(0, form.listCursor());
        assertNull(form.selectedRoom(), "sin salas no hay selección");
    }

    @Test
    void moveListCursorDaLaVuelta() {
        RoomMenuForm form = new RoomMenuForm();
        form.setPublicRooms(List.of(sala("AAAA", 1, RoomState.OPEN),
                sala("BBBB", 2, RoomState.OPEN)));
        form.moveListCursor(1);
        assertEquals(1, form.listCursor());
        form.moveListCursor(1);
        assertEquals(0, form.listCursor(), "da la vuelta al principio");
        form.moveListCursor(-1);
        assertEquals(1, form.listCursor(), "y hacia atrás");
    }

    @Test
    void canJoinSelectedSoloConSalaAbiertaYPuestoLibre() {
        RoomMenuForm form = new RoomMenuForm();
        // Caso que cumple: abierta con puesto libre.
        form.setPublicRooms(List.of(sala("AAAA", 2, RoomState.OPEN)));
        assertTrue(form.canJoinSelected());
        // Caso que viola: llena.
        form.setPublicRooms(List.of(sala("BBBB", 3, RoomState.OPEN)));
        assertFalse(form.canJoinSelected(), "llena: no admite a nadie");
        // Caso que viola: en partida (aunque tenga puesto).
        form.setPublicRooms(List.of(sala("CCCC", 1, RoomState.IN_MATCH)));
        assertFalse(form.canJoinSelected(), "en partida: no se une");
        // Cuenta regresiva tampoco.
        form.setPublicRooms(List.of(sala("DDDD", 1, RoomState.COUNTDOWN)));
        assertFalse(form.canJoinSelected());
    }

    @Test
    void fieldLabelDescribeLaOpcionConVisibilidad() {
        RoomMenuForm form = new RoomMenuForm();
        assertEquals("Partida rápida", form.fieldLabel());
        form.selectField(RoomMenuForm.Field.CREATE_ROOM);
        assertEquals("Crear sala (PÚBLICA)", form.fieldLabel());
        form.toggleCreateVisibility();
        assertEquals("Crear sala (PRIVADA)", form.fieldLabel());
        form.selectField(RoomMenuForm.Field.JOIN_ROOM);
        assertEquals("Unirse con código", form.fieldLabel());
        form.selectField(RoomMenuForm.Field.PUBLIC_LIST);
        assertEquals("Salas públicas", form.fieldLabel());
    }
}