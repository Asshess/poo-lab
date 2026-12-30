package ve.ucab.crystalheist.item;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Tests de {@link BonusFactory} (doc 02 §5, patrón Factory; F3 fase 4):
 * creación determinista con semilla fija (RF-18, regla de oro 4) y
 * reconstrucción por código (la usa el codec al decodificar el
 * {@code Snapshot}).
 */
class BonusFactoryTest {

    /** Con semilla fija la secuencia de tipos es determinista (caso que la
     *  viola: {@code new Random()} sin semilla — dos corridas distintas). */
    @Test
    void createConSemillaFijaEsDeterminista() {
        int[] primera = tipos(new Random(7), 12);
        int[] segunda = tipos(new Random(7), 12);
        assertArrayEquals(primera, segunda,
                "la misma semilla debe dar la misma secuencia de tipos");
    }

    /** Con suficientes tiradas aparecen los cuatro tipos (caso que la viola:
     *  la factory solo crea un subtipo). */
    @Test
    void createPuedeProducirLosCuatroTipos() {
        int[] tipos = tipos(new Random(11), 80);
        Set<Integer> vistos = new HashSet<>();
        for (int tipo : tipos) {
            vistos.add(tipo);
        }
        assertEquals(4, vistos.size(), "con 80 tiradas deben salir los 4 tipos");
    }

    /** byCode reconstruye cada subtipo con su código (caso que la viola: dos
     *  códigos al mismo subtipo). */
    @Test
    void byCodeReconstruyeCadaSubtipo() {
        Vec2 pos = new Vec2(2.5f, 3.5f);
        assertTrue(BonusFactory.byCode(Bonus.CODE_HEALTH, 1, pos) instanceof HealthPotion);
        assertTrue(BonusFactory.byCode(Bonus.CODE_BOOSTER, 2, pos) instanceof SpeedBooster);
        assertTrue(BonusFactory.byCode(Bonus.CODE_SUPERCHARGER, 3, pos) instanceof Supercharger);
        assertTrue(BonusFactory.byCode(Bonus.CODE_CAMOUFLAGE, 4, pos) instanceof Camouflage);
        // ida y vuelta código -> instancia -> código
        for (int code = Bonus.CODE_HEALTH; code <= Bonus.CODE_CAMOUFLAGE; code++) {
            assertEquals(code, BonusFactory.byCode(code, 9, pos).typeCode());
        }
    }

    /** Un código inválido se rechaza (caso que la viola: devolver null o un
     *  subtipo por defecto). */
    @Test
    void byCodeInvalidoLanzaExcepcion() {
        Vec2 pos = new Vec2(1.5f, 1.5f);
        assertThrows(IllegalArgumentException.class,
                () -> BonusFactory.byCode(Bonus.CODE_CAMOUFLAGE + 1, 1, pos));
        assertThrows(IllegalArgumentException.class,
                () -> BonusFactory.byCode(-1, 1, pos));
    }

    private static int[] tipos(Random random, int n) {
        int[] tipos = new int[n];
        Vec2 pos = new Vec2(1.5f, 1.5f);
        for (int i = 0; i < n; i++) {
            tipos[i] = BonusFactory.create(random, i + 1, pos).typeCode();
        }
        return tipos;
    }
}