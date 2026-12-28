package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.ability.AbilityType;
import ve.ucab.crystalheist.event.AbilityUsed;
import ve.ucab.crystalheist.event.BlockDestroyed;
import ve.ucab.crystalheist.event.BonusPicked;
import ve.ucab.crystalheist.event.BonusSpawned;
import ve.ucab.crystalheist.event.CountdownCancelled;
import ve.ucab.crystalheist.event.CountdownStarted;
import ve.ucab.crystalheist.event.CrystalDeposited;
import ve.ucab.crystalheist.event.CrystalDropped;
import ve.ucab.crystalheist.event.CrystalPicked;
import ve.ucab.crystalheist.event.CrystalSpawned;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.GuardAlerted;
import ve.ucab.crystalheist.event.GuardLostTarget;
import ve.ucab.crystalheist.event.HeroDamaged;
import ve.ucab.crystalheist.event.HeroDied;
import ve.ucab.crystalheist.event.HeroRespawned;
import ve.ucab.crystalheist.event.SuddenDeathStarted;
import ve.ucab.crystalheist.event.TrapExploded;
import ve.ucab.crystalheist.event.TrapPlaced;
import ve.ucab.crystalheist.event.WallPlaced;
import ve.ucab.crystalheist.event.WallRejected;
import ve.ucab.crystalheist.item.Bonus;
import ve.ucab.crystalheist.net.EventKind;
import ve.ucab.crystalheist.net.GameEventMsg;

/**
 * Tests del mapeo evento → sonido (F4): todos los {@link EventKind} tienen
 * cue salvo {@code BONUS_SPAWNED} (silencioso por diseño), el mapeo de red
 * y el de dominio son espejo uno a uno, el pitch de la recogida (S8) sube
 * con tope, la cue aplasta sus rangos y rechaza nombres vacíos, y cada
 * nombre del catálogo existe como recurso en el classpath (integridad con
 * los WAV que genera {@code SfxGenerator}).
 */
class SfxMapTest {

    private static final float EPS = 1e-6f;

    @Test
    void todoEventoDeRedTieneCueSalvoElNacimientoDeBonus() {
        for (EventKind kind : EventKind.values()) {
            // Payload completo V6: bonusType 0 (válido), radius 3, seconds 2,
            // source 1 — los eventos nuevos leen sus campos y la cue no
            // puede depender de valores «no aplica».
            GameEventMsg e = new GameEventMsg(kind, 1, 1, 5, null, 1, 1, 0, 3, 2, 1, null);
            SfxMap.SfxCue cue = SfxMap.eventCue(e, 3);
            if (kind == EventKind.BONUS_SPAWNED) {
                assertNull(cue,
                        "BONUS_SPAWNED es silencioso por diseño (lo marca el snapshot)");
            } else {
                assertNotNull(cue, kind + " debe tener SFX asignado");
                assertTrue(SfxMap.SFX_NAMES.contains(cue.name()),
                        kind + " apunta a un nombre fuera del catálogo: " + cue.name());
            }
        }
    }

    /**
     * F4 fase 5 (V6, decisión de F4 fase 1(c)): cada bonus suena con su
     * variante; un código desconocido (o -1, «no aplica») cae al genérico.
     */
    @Test
    void cadaBonusTieneSuVarianteDeSfx() {
        assertEquals("bonus_health", SfxMap.bonusCue(Bonus.CODE_HEALTH).name());
        assertEquals("bonus_booster", SfxMap.bonusCue(Bonus.CODE_BOOSTER).name());
        assertEquals("bonus_supercharger", SfxMap.bonusCue(Bonus.CODE_SUPERCHARGER).name());
        assertEquals("bonus_camouflage", SfxMap.bonusCue(Bonus.CODE_CAMOUFLAGE).name());
        assertEquals("bonus", SfxMap.bonusCue(-1).name(), "«no aplica» cae al genérico");
        assertEquals("bonus", SfxMap.bonusCue(99).name(), "código desconocido cae al genérico");
    }

    @Test
    void laHabilidadUsaElSfxDeSuTipo() {
        SfxMap.SfxCue perforante = SfxMap.eventCue(
                GameEventMsg.abilityUsed(1, AbilityType.PIERCING_SHOT), 0);
        assertEquals("pierce_shot", perforante.name());

        SfxMap.SfxCue escudo = SfxMap.eventCue(
                GameEventMsg.abilityUsed(1, AbilityType.TANK_SHIELD), 0);
        assertEquals("shield_on", escudo.name());

        // Sin tipo (evento futuro o defectuoso): chime genérico, no falla.
        SfxMap.SfxCue generica = SfxMap.eventCue(
                GameEventMsg.abilityUsed(1, null), 0);
        assertEquals("ability", generica.name());
    }

    @Test
    void elMapeoDeDominioEsEspejoDelDeRed() {
        record Par(GameEvent dominio, GameEventMsg red) {
        }
        Par[] pares = {
                new Par(new HeroDamaged(1, 5), GameEventMsg.heroDamaged(1, 5)),
                new Par(new AbilityUsed(1, AbilityType.PIERCING_SHOT),
                        GameEventMsg.abilityUsed(1, AbilityType.PIERCING_SHOT)),
                new Par(new AbilityUsed(1, AbilityType.TANK_SHIELD),
                        GameEventMsg.abilityUsed(1, AbilityType.TANK_SHIELD)),
                new Par(new BlockDestroyed(2, 3), GameEventMsg.blockDestroyed(2, 3)),
                new Par(new WallRejected(1, 2, 3), GameEventMsg.wallRejected(1, 2, 3)),
                new Par(new CrystalSpawned(7), GameEventMsg.crystalSpawned()),
                new Par(new CrystalPicked(7, 1), GameEventMsg.crystalPicked(1)),
                new Par(new HeroDied(1), GameEventMsg.heroDied(1)),
                new Par(new HeroRespawned(1), GameEventMsg.heroRespawned(1)),
                new Par(new CrystalDropped(7, 1), GameEventMsg.crystalDropped(1)),
                new Par(new CrystalDeposited(1, 3), GameEventMsg.crystalDeposited(1)),
                new Par(new GuardAlerted(4, 1), GameEventMsg.guardAlerted(4, 1)),
                new Par(new GuardLostTarget(4), GameEventMsg.guardLostTarget(4)),
                new Par(new TrapPlaced(1, 2, 3), GameEventMsg.trapPlaced(1, 2, 3)),
                new Par(new TrapExploded(2, 3), GameEventMsg.trapExploded(2, 3)),
                new Par(new WallPlaced(1, 2, 3), GameEventMsg.wallPlaced(1, 2, 3)),
                new Par(new BonusSpawned(9, 1), GameEventMsg.bonusSpawned(1)),
                new Par(new BonusPicked(1, 1), GameEventMsg.bonusPicked(1, 1)),
                new Par(new CountdownStarted(1), GameEventMsg.countdownStarted(1)),
                new Par(new CountdownCancelled(2), GameEventMsg.countdownCancelled(2)),
                new Par(new SuddenDeathStarted(), GameEventMsg.suddenDeath()),
        };
        for (Par par : pares) {
            SfxMap.SfxCue delDominio = SfxMap.domainCue(par.dominio(), 3);
            SfxMap.SfxCue deRed = SfxMap.eventCue(par.red(), 3);
            if (delDominio == null || deRed == null) {
                assertEquals(delDominio == null, deRed == null,
                        "silencioso en un modo y no en el otro: " + par.dominio());
                continue;
            }
            assertEquals(deRed.name(), delDominio.name(),
                    "nombre distinto entre modos: " + par.dominio());
            assertEquals(deRed.volume(), delDominio.volume(), EPS,
                    "volumen distinto entre modos: " + par.dominio());
            assertEquals(deRed.pitch(), delDominio.pitch(), EPS,
                    "pitch distinto entre modos: " + par.dominio());
        }
    }

    @Test
    void elPitchDeRecogidaSubeConLosCristalesYTieneTope() {
        assertEquals(1.0f, SfxMap.pickupPitch(0), EPS, "sin cristales: pitch neutro");
        assertEquals(1.06f, SfxMap.pickupPitch(1), EPS);
        assertEquals(1.36f, SfxMap.pickupPitch(6), EPS);
        assertEquals(1.72f, SfxMap.pickupPitch(12), EPS, "tope en 12 (+72 %)");
        assertEquals(1.72f, SfxMap.pickupPitch(50), EPS, "por encima del tope no sube");
        assertEquals(1.0f, SfxMap.pickupPitch(-3), EPS, "negativo no baja de 1");
    }

    @Test
    void laCueAplastaSusRangos() {
        SfxMap.SfxCue arriba = new SfxMap.SfxCue("x", 5f, 5f);
        assertEquals(2f, arriba.pitch(), EPS, "pitch tope 2");
        assertEquals(1f, arriba.volume(), EPS, "volumen tope 1");
        SfxMap.SfxCue abajo = new SfxMap.SfxCue("x", 0.01f, -1f);
        assertEquals(0.5f, abajo.pitch(), EPS, "pitch piso 0.5");
        assertEquals(0f, abajo.volume(), EPS, "volumen piso 0");
        SfxMap.SfxCue neutra = SfxMap.SfxCue.of("shoot");
        assertEquals(1f, neutra.pitch(), EPS);
        assertEquals(1f, neutra.volume(), EPS);
    }

    @Test
    void laCueRechazaNombresVacios() {
        assertThrows(IllegalArgumentException.class, () -> new SfxMap.SfxCue("", 1f, 1f));
        assertThrows(IllegalArgumentException.class, () -> new SfxMap.SfxCue("   ", 1f, 1f));
        assertThrows(IllegalArgumentException.class, () -> new SfxMap.SfxCue(null, 1f, 1f));
    }

    @Test
    void todosLosCuesDeInterfazEstanEnElCatalogo() {
        for (SfxMap.UiCue cue : SfxMap.UiCue.values()) {
            assertTrue(SfxMap.SFX_NAMES.contains(cue.cue().name()),
                    "UiCue " + cue + " apunta a un nombre fuera del catálogo");
        }
    }

    @Test
    void elCatalogoEsElDocumentadoYTodosSusWavExisten() {
        // 4 de F1 + 24 del catálogo F4 (doc 06 §6.2 + heartbeat de A11)
        // + 10 del contrato V6 (F4 fase 5: 4 variantes de bonus y 6 cues de
        // eventos M1-M9).
        assertEquals(38, SfxMap.SFX_NAMES.size(),
                "el catálogo cambió: actualiza SfxGenerator y CREDITS.md");
        for (String name : SfxMap.SFX_NAMES) {
            assertNotNull(SfxMapTest.class.getResource("/sfx/" + name + ".wav"),
                    "falta el recurso sfx/" + name + ".wav (corre SfxGenerator)");
        }
        // Pistas de música (doc 06 §6.3).
        for (String track : new String[] {"menu_loop", "match_loop", "final_loop"}) {
            assertNotNull(SfxMapTest.class.getResource("/music/" + track + ".wav"),
                    "falta el recurso music/" + track + ".wav (corre SfxGenerator)");
        }
    }
}