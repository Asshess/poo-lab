package ve.ucab.crystalheist.net;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.guard.GuardStateType;
import ve.ucab.crystalheist.hero.HeroClass;

/**
 * Casos que el codec debe rechazar con {@link ProtocolException}: tipo
 * desconocido, longitud inválida, frame truncado, payload truncado y cadena
 * UTF corrupta (doc 04 §4 y §7: se cierra esa conexión, el servidor sigue).
 */
class MessageCodecRejectTest {

    /** Codifica un mensaje a bytes de red. */
    private static byte[] wire(Message message) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bos);
            MessageCodec.write(message, out);
            return bos.toByteArray();
        } catch (ProtocolException e) {
            throw new IllegalStateException("codificar no debería fallar", e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Lee los bytes de red y devuelve la {@link ProtocolException} esperada;
     * falla el test si no se lanza, o si llega otra excepción.
     */
    private static ProtocolException readExpectingFailure(byte[] wireBytes) {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(wireBytes));
        try {
            MessageCodec.read(in);
        } catch (ProtocolException e) {
            return e;
        } catch (IOException e) {
            throw new AssertionError("se esperaba ProtocolException, llegó " + e, e);
        }
        throw new AssertionError("se esperaba ProtocolException, pero read() no falló");
    }

    // Caso que viola: longitud negativa.

    @Test
    void longitudNegativaEsProtocolException() {
        byte[] wire = {(byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFB, 1};
        readExpectingFailure(wire);
    }

    // Caso que viola: longitud por encima de 64 KB.

    @Test
    void longitudAcimaDe64KBEsProtocolException() {
        byte[] wire = new byte[5];
        int length = Protocol.MAX_MESSAGE_BYTES + 1;
        wire[0] = (byte) (length >> 24);
        wire[1] = (byte) (length >> 16);
        wire[2] = (byte) (length >> 8);
        wire[3] = (byte) length;
        wire[4] = 1;
        readExpectingFailure(wire);
    }

    // Caso que viola: cuerpo vacío (longitud 0).

    @Test
    void longitudCeroEsProtocolException() {
        byte[] wire = {0, 0, 0, 0};
        readExpectingFailure(wire);
    }

    // Caso que viola: tipo de mensaje desconocido (99 no existe).

    @Test
    void tipoDesconocidoEsProtocolException() {
        byte[] wire = {(byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x02, (byte) 99, 0};
        ProtocolException e = readExpectingFailure(wire);
        assertTrue(e.getMessage().contains("desconocido"),
                "el mensaje debe indicar que el tipo es desconocido: " + e.getMessage());
    }

    // Caso que viola: frame truncado a mitad de payload.

    @Test
    void frameTruncadoAMitadDePayloadEsProtocolException() {
        byte[] wire = wire(new Hello(Protocol.VERSION, "Ana", "clave"));
        byte[] truncated = Arrays.copyOf(wire, wire.length - 3);
        readExpectingFailure(truncated);
    }

    // Caso que viola: payload con menos bytes de los que declara el tipo
    // (un Hello necesita 1+4+UTF+UTF bytes; aquí solo 5).

    @Test
    void payloadTruncadoEsProtocolException() {
        byte[] wire = {(byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x05,
                (byte) MessageType.HELLO.ordinal(), 1, 0, 0, 0};
        readExpectingFailure(wire);
    }

    // Caso que viola: cadena UTF corrupta en el nombre del Hello.

    @Test
    void cadenaUTFCorruptaEsProtocolException() {
        byte[] body = {
                (byte) MessageType.HELLO.ordinal(), // tipo
                0, 0, 0, 1, // version
                0, 2, // longitud UTF = 2
                (byte) 0xFF, (byte) 0x01, // bytes UTF inválidos
                0, 0 // password vacío
        };
        byte[] wire = new byte[body.length + 4];
        int length = body.length;
        wire[0] = (byte) (length >> 24);
        wire[1] = (byte) (length >> 16);
        wire[2] = (byte) (length >> 8);
        wire[3] = (byte) length;
        System.arraycopy(body, 0, wire, 4, body.length);
        readExpectingFailure(wire);
    }

    // Caso que viola: código de enum fuera de rango (clase 99).

    @Test
    void codigoDeEnumFueraDeRangoEsProtocolException() {
        byte[] wire = wire(new ChooseClass(HeroClass.SHOOTER));
        wire[wire.length - 1] = (byte) 99;
        ProtocolException e = readExpectingFailure(wire);
        assertTrue(e.getMessage().contains("inválido"),
                "el mensaje debe indicar que el código es inválido: " + e.getMessage());
    }

    // Caso que viola (F4 fase 5, V6): código de bonus fuera de 0..3 en un
    // evento — mismo criterio de validación que el snapshot.

    @Test
    void bonusTypeFueraDeRangoEsProtocolException() {
        byte[] wire = wire(GameEventMsg.bonusSpawned(ve.ucab.crystalheist.item.Bonus.CODE_HEALTH));
        // El byte de bonusType es el último del payload del evento.
        wire[wire.length - 1] = (byte) 9;
        ProtocolException e = readExpectingFailure(wire);
        assertTrue(e.getMessage().contains("bonus"),
                "el mensaje debe nombrar el bonus inválido: " + e.getMessage());
    }

    // Caso que viola (F4 fase 7, V7): código de cristal (kind) fuera de
    // {1, 3} en el snapshot — mismo criterio de validación que el bonus.
    // El kind viaja tras el portador de cada cristal.

    @Test
    void cristalKindFueraDeRangoEsProtocolException() {
        Message snapshot = new Snapshot(1L,
                List.of(), List.of(),
                List.of(new Snapshot.SnapshotCrystal(7, (short) 100, (short) 200, -1)),
                List.of(), List.of(), List.of());
        byte[] wire = wire(snapshot);
        // Patrón exacto del cristal en el alambre: id(4) + x(2) + y(2) +
        // carrierId(4) + kind(4). Se corrompe el kind a 2 (solo valen
        // 1 = normal y 3 = mayor).
        byte[] patron = {0, 0, 0, 7, 0, 100, 0, (byte) 0xC8,
                (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, 0, 0, 0, 1};
        int idx = indexOf(wire, patron);
        assertTrue(idx >= 0, "el cristal debe estar en el alambre con su kind=1");
        wire[idx + patron.length - 1] = 2; // kind inválido
        ProtocolException e = readExpectingFailure(wire);
        assertTrue(e.getMessage().contains("cristal"),
                "el mensaje debe nombrar el cristal inválido: " + e.getMessage());
    }

    // Caso que viola (F4 M7, V9): código de variante de guardia (kind)
    // fuera de {0, 1} en el snapshot — mismo criterio de validación que el
    // cristal y el bonus. El kind viaja tras la mirada de cada guardia.

    @Test
    void guardKindFueraDeRangoEsProtocolException() {
        Message snapshot = new Snapshot(1L,
                List.of(), List.of(), List.of(),
                List.of(new Snapshot.SnapshotGuard(1, (short) 310, (short) 190, (short) 80,
                        GuardStateType.CHASE, (short) -10, (short) 0)),
                List.of(), List.of());
        byte[] wire = wire(snapshot);
        // Patrón exacto del guardia en el alambre: id(4) + x(2) + y(2) +
        // hp(2) + state(1) + facingX(2) + facingY(2) + kind(1) = 16 bytes.
        // Se corrompe el kind a 2 (solo valen 0 = común y 1 = sabueso).
        byte[] patron = {0, 0, 0, 1, 1, 54, 0, (byte) 0xBE, 0, 80, 1,
                (byte) 0xFF, (byte) 0xF6, 0, 0, 0};
        int idx = indexOf(wire, patron);
        assertTrue(idx >= 0, "el guardia debe estar en el alambre con su kind=0");
        wire[idx + patron.length - 1] = 2; // kind inválido
        ProtocolException e = readExpectingFailure(wire);
        assertTrue(e.getMessage().contains("guardia"),
                "el mensaje debe nombrar el guardia inválido: " + e.getMessage());
    }

    /** @return la primera posición de {@code aguja} en {@code bytes}, o -1. */
    private static int indexOf(byte[] bytes, byte[] aguja) {
        outer:
        for (int i = 0; i + aguja.length <= bytes.length; i++) {
            for (int j = 0; j < aguja.length; j++) {
                if (bytes[i + j] != aguja[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    // Caso que cumple: un frame válido decodifica sin excepción.

    @Test
    void unFrameValidoNoLanza() throws Exception {
        byte[] wire = wire(new Hello(Protocol.VERSION, "Ana", "clave"));
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(wire));
        Message decoded = MessageCodec.read(in);
        assertInstanceOf(Hello.class, decoded);
    }
}
