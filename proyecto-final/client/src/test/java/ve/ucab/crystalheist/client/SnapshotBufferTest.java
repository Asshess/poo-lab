package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.net.HeroState;
import ve.ucab.crystalheist.net.Snapshot;

/**
 * Tests del {@link SnapshotBuffer} (plan 04 §5): interpolación lineal
 * entre llegadas, buffer limitado, y comportamiento con datos
 * incompletos (vacío, primer/último snapshot, snapshot perdido).
 */
class SnapshotBufferTest {

    private static Snapshot heroEn(int xTenths, int yTenths) {
        return new Snapshot(1L,
                java.util.List.of(new Snapshot.SnapshotHero(1,
                        (short) xTenths, (short) yTenths, (short) 100,
                        true, HeroState.ACTIVE, HeroClass.SHOOTER, 0, 0, 0)),
                java.util.List.of(),
                java.util.List.of());
    }

    private static SnapshotBuffer.InterpolatedHero solo(SnapshotBuffer buffer, long now) {
        SnapshotBuffer.Sample sample = buffer.sample(now, 100);
        assertFalse(sample.heroes().isEmpty());
        return sample.heroes().get(0);
    }

    @Test
    void bufferVacioNoDevuelveMuestra() {
        SnapshotBuffer buffer = new SnapshotBuffer();
        assertTrue(buffer.isEmpty());
        assertNull(buffer.sample(1000, 100));
        assertNull(buffer.latest());
    }

    @Test
    void unSoloSnapshotSeDevuelveSinInterpolar() {
        SnapshotBuffer buffer = new SnapshotBuffer();
        buffer.add(heroEn(100, 50), 1000);
        // dibujo 100 ms atrasado: el único snapshot disponible
        SnapshotBuffer.InterpolatedHero h = solo(buffer, 1200);
        assertEquals(10.0f, h.x(), 0.001f);
        assertEquals(5.0f, h.y(), 0.001f);
        assertEquals(100, h.hp());
        assertTrue(h.alive());
        assertEquals(HeroState.ACTIVE, h.state());
        assertEquals(HeroClass.SHOOTER, h.heroClass());
    }

    @Test
    void dosSnapshotsSeInterpolarLinealmenteEntreLlegadas() {
        SnapshotBuffer buffer = new SnapshotBuffer();
        buffer.add(heroEn(100, 50), 1000); // (10, 5)
        buffer.add(heroEn(200, 50), 1100); // (20, 5)
        // dibujo en t=1050 → 100 ms atrás = 950... antes de la primera:
        // se usa la primera sin extrapolar
        SnapshotBuffer.InterpolatedHero antes = solo(buffer, 1040);
        assertEquals(10.0f, antes.x(), 0.001f, "antes de la primera llegada: la primera");
        // t=1150 → dibujo en 1050: mitad entre las llegadas
        SnapshotBuffer.InterpolatedHero medio = solo(buffer, 1150);
        assertEquals(15.0f, medio.x(), 0.001f,
                "a mitad entre llegadas debe estar a mitad de posición");
        assertEquals(5.0f, medio.y(), 0.001f);
        // t=1300 → dibujo en 1200: después de la última: la última, sin extrapolar
        SnapshotBuffer.InterpolatedHero despues = solo(buffer, 1300);
        assertEquals(20.0f, despues.x(), 0.001f,
                "después de la última llegada: la última (sin extrapolar)");
    }

    private static Snapshot heroEstado(int xTenths, int yTenths, HeroState state,
            int carried, int deposited, int respawnTicks) {
        return new Snapshot(1L,
                java.util.List.of(new Snapshot.SnapshotHero(1,
                        (short) xTenths, (short) yTenths, (short) 100,
                        state != HeroState.DEAD, state, HeroClass.SHOOTER,
                        carried, deposited, respawnTicks)),
                java.util.List.of(),
                java.util.List.of());
    }

    // Un respawn es un teletransporte (muerto en el sitio de la muerte →
    // vivo en el spawn): si se interpolara, el héroe «deslizaría» a través
    // del mapa entre ambos. Caso que la viola: interpolación sin guarda.

    @Test
    void unRespawnNoInterpolaElSaltoDelMuertoAlSpawn() {
        SnapshotBuffer buffer = new SnapshotBuffer();
        buffer.add(heroEstado(100, 50, HeroState.DEAD, 0, 0, 150), 1000); // muerto en (10, 5)
        buffer.add(heroEstado(20, 20, HeroState.ACTIVE, 0, 0, 0), 1100); // renace en (2, 2)
        // t=1150 → dibujo en 1050: mitad entre las llegadas. Sin la guarda,
        // x sería 10 + (2-10)*0.5 = 6 (deslizando); con la guarda, la posición
        // base (la del snapshot muerto), sin interpolación.
        SnapshotBuffer.InterpolatedHero h = solo(buffer, 1150);
        assertEquals(10.0f, h.x(), 0.001f,
                "un cambio de estado (respawn) no debe interpolar la posición");
        assertEquals(HeroState.DEAD, h.state(), "a t=1050 aún no ha renacido");
    }

    // deposited y respawnTicks viajan en la muestra (F3 fase 2).

    @Test
    void depositedYRespawnTicksViajanEnLaMuestra() {
        SnapshotBuffer buffer = new SnapshotBuffer();
        buffer.add(heroEstado(50, 50, HeroState.DEAD, 3, 7, 150), 1000);
        SnapshotBuffer.InterpolatedHero h = solo(buffer, 1200);
        assertEquals(3, h.carried());
        assertEquals(7, h.deposited(), "el puntaje depositado debe viajar en la muestra");
        assertEquals(150, h.respawnTicks(), "los ticks de respawn deben viajar en la muestra");
        assertEquals(HeroState.DEAD, h.state());
    }

    @Test
    void snapshotPerdidoSeCruzaConElRatioDeTiemposReales() {
        // llega 1 a t=1000 (pos 10), el de t=1100 se pierde,
        // llega 2 a t=1300 (pos 30): la interpolación cruza el hueco
        SnapshotBuffer buffer = new SnapshotBuffer();
        buffer.add(heroEn(100, 0), 1000);
        buffer.add(heroEn(300, 0), 1300);
        // t=1500 → dibujo en 1400: ratio (1400-1000)/(1300-1000) = 4/3 > 1 → última
        SnapshotBuffer.InterpolatedHero ultimo = solo(buffer, 1500);
        assertEquals(30.0f, ultimo.x(), 0.001f);
        // t=1200 → dibujo en 1100: ratio 1/3 → pos 10 + (30-10)/3 = 16.67
        SnapshotBuffer.InterpolatedHero medio = solo(buffer, 1200);
        assertEquals(16.666f, medio.x(), 0.05f,
                "con hueco, el tramo queda más rápido pero sin salto");
    }

    @Test
    void soloSeConservanUltimosSnapshots() {
        SnapshotBuffer buffer = new SnapshotBuffer();
        for (int i = 0; i < 10; i++) {
            buffer.add(heroEn(i * 10, 0), 1000 + i * 100);
        }
        // quedan los últimos 3: llegadas 1700 (x=7), 1800 (x=8), 1900 (x=9)
        // dibujar en t=1850 → t=1750: a mitad entre el 1700 y el 1800
        SnapshotBuffer.InterpolatedHero h = solo(buffer, 1850);
        assertEquals(7.5f, h.x(), 0.001f, "interpola dentro de la ventana conservada");
    }

    @Test
    void latestDevuelveElSnapshotMasReciente() {
        SnapshotBuffer buffer = new SnapshotBuffer();
        buffer.add(heroEn(100, 0), 1000);
        buffer.add(heroEn(200, 0), 1100);
        assertEquals(20, buffer.latest().heroes().get(0).xTenths() / 10);
    }

    @Test
    void losProyectilesTambienSeInterpolar() {
        Snapshot s1 = new Snapshot(1,
                java.util.List.of(),
                java.util.List.of(new Snapshot.SnapshotProjectile(7, (short) 100,
                        (short) 50, ve.ucab.crystalheist.model.Direction.EAST)),
                java.util.List.of());
        Snapshot s2 = new Snapshot(2,
                java.util.List.of(),
                java.util.List.of(new Snapshot.SnapshotProjectile(7, (short) 300,
                        (short) 50, ve.ucab.crystalheist.model.Direction.EAST)),
                java.util.List.of());
        SnapshotBuffer buffer = new SnapshotBuffer();
        buffer.add(s1, 1000);
        buffer.add(s2, 1100);
        SnapshotBuffer.Sample sample = buffer.sample(1150, 100);
        assertEquals(1, sample.projectiles().size());
        assertEquals(20.0f, sample.projectiles().get(0).x(), 0.001f,
                "proyectil a mitad entre llegadas: posición intermedia");
    }
}
