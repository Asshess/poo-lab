package ve.ucab.crystalheist.client;

import java.util.List;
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
import ve.ucab.crystalheist.net.GameEventMsg;

/**
 * Mapeo evento → sonido (doc {@code 06} §6.2, F4). Clase <b>pura</b> (sin
 * libGDX): dado un evento de juego decide qué SFX suena, con qué pitch y
 * con qué volumen; {@link GameAudio} reproduce la cue. Los tests cubren
 * todos los {@link ve.ucab.crystalheist.net.EventKind} y los eventos de
 * dominio, y comprueban que cada nombre existe como recurso.
 *
 * <p>El pitch de la recogida (S8, doc {@code 07} §2) sube con los
 * cristales que carga el héroe (tope +72 %): cargar mucho «suena» a más
 * valioso. El mismo mapeo sirve a los dos modos: {@link #eventCue} para
 * eventos de red ({@link GameEventMsg}) y {@link #domainCue} para eventos
 * de dominio ({@link GameEvent}, modo solo).</p>
 *
 * <p>Desde el contrato V6 (F4 fase 5) los bonus suenan con su variante
 * ({@link #bonusCue}): el evento de red viaja con el tipo y cada bonus
 * tiene su carácter. El nacimiento sigue siendo silencioso por diseño (lo
 * marca el snapshot en el mapa y sonaría spam). Los ocho eventos de las
 * mecánicas M1-M9 (doc 16 §6) también tienen cue desde V6, aunque cada
 * mecánica se active en su fase de F4.</p>
 */
public final class SfxMap {

    /**
     * Cue de sonido: nombre del recurso (sin extensión, dentro de
     * {@code sfx/}), pitch (reproducción, 0.5..2) y volumen (0..1).
     */
    public record SfxCue(String name, float pitch, float volume) {

        public SfxCue {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("la cue necesita un nombre de SFX");
            }
            pitch = Math.max(0.5f, Math.min(pitch, 2f));
            volume = Math.max(0f, Math.min(volume, 1f));
        }

        /** Cue a volumen y pitch neutros. */
        public static SfxCue of(String name) {
            return new SfxCue(name, 1f, 1f);
        }
    }

    /** Cues de interfaz (menús, lobby, cuenta). */
    public enum UiCue {
        /** Mover el cursor en un menú. */
        HOVER("ui_hover"),
        /** Confirmar en un menú o lobby. */
        CLICK("ui_click"),
        /** «Listo» en el lobby. */
        READY("ready"),
        /** Fanfarria de inicio de partida. */
        MATCH_START("match_start"),
        /** Sting de victoria. */
        VICTORY("victory"),
        /** Sting de derrota. */
        DEFEAT("defeat"),
        /** Tic-tac de segundo (cuenta 3-2-1 y cuenta final). */
        TICK("count_tick");

        private final String file;

        UiCue(String file) {
            this.file = file;
        }

        /** @return la cue de este botón de interfaz. */
        public SfxCue cue() {
            return SfxCue.of(file);
        }
    }

    /**
     * Catálogo de SFX sintetizados (nombres de recurso en {@code sfx/}).
     * {@link GameAudio} los carga todos al arrancar; {@link #eventCue},
     * {@link #domainCue} y {@link UiCue} solo emiten nombres de esta
     * lista (test de integridad).
     */
    public static final List<String> SFX_NAMES = List.of(
            "shoot", "hit", "block_break", "ability",
            "ui_hover", "ui_click", "ready", "count_tick", "match_start",
            "victory", "defeat", "death", "respawn", "shield_on", "heartbeat",
            "pierce_shot", "trap_place", "trap_explode",
            "crystal_spawn", "crystal_pickup", "crystal_drop", "deposit",
            "bonus", "guard_alert", "guard_lost", "guard_chase",
            "core_hum", "final_alarm",
            // F4 fase 5 (V6): variantes de bonus y eventos M1-M9.
            "bonus_health", "bonus_booster", "bonus_supercharger",
            "bonus_camouflage",
            "noise_ping", "surge_alarm", "surge_burst", "leader_ping",
            "dash_whoosh", "awards");

    private SfxMap() {
    }

    /**
     * Cue de un evento de red (modo online).
     *
     * @param e evento del servidor
     * @param carried cristales que carga el héroe local (pitch de la
     *                recogida, S8)
     * @return la cue, o {@code null} si el evento es silencioso por diseño
     */
    public static SfxCue eventCue(GameEventMsg e, int carried) {
        return switch (e.kind()) {
            case HERO_DAMAGED -> SfxCue.of("hit");
            case ABILITY_USED -> e.ability() == AbilityType.PIERCING_SHOT
                    ? SfxCue.of("pierce_shot")
                    : e.ability() == AbilityType.TANK_SHIELD
                            ? new SfxCue("shield_on", 1f, 0.9f)
                            : SfxCue.of("ability");
            case BLOCK_DESTROYED -> SfxCue.of("block_break");
            case WALL_REJECTED -> new SfxCue("hit", 0.8f, 0.7f);
            case CRYSTAL_SPAWNED -> new SfxCue("crystal_spawn", 1f, 0.35f);
            case CRYSTAL_PICKED -> new SfxCue("crystal_pickup", pickupPitch(carried), 0.9f);
            case HERO_DIED -> SfxCue.of("death");
            case HERO_RESPAWNED -> new SfxCue("respawn", 1f, 0.9f);
            case CRYSTAL_DROPPED -> new SfxCue("crystal_drop", 1f, 0.8f);
            case CRYSTAL_DEPOSITED -> SfxCue.of("deposit");
            case GUARD_ALERTED -> SfxCue.of("guard_alert");
            case GUARD_LOST_TARGET -> new SfxCue("guard_lost", 1f, 0.8f);
            case TRAP_PLACED -> new SfxCue("trap_place", 1f, 0.9f);
            case TRAP_EXPLODED -> SfxCue.of("trap_explode");
            case WALL_PLACED -> new SfxCue("ability", 1f, 0.9f);
            // El nacimiento de bonus lo marca el snapshot en el mapa: el
            // sonido sería spam (decisión de F3 fase 4, mantuida).
            case BONUS_SPAWNED -> null;
            // V6: el evento viaja con el tipo — variante por bonus.
            case BONUS_PICKED -> bonusCue(e.bonusType());
            case COUNTDOWN_STARTED -> SfxCue.of("final_alarm");
            case COUNTDOWN_CANCELLED -> new SfxCue("guard_lost", 1.1f, 0.7f);
            case SUDDEN_DEATH -> new SfxCue("final_alarm", 0.9f, 1f);
            // F4 fase 5 (V6, doc 16 §6): eventos de las mecánicas M1-M9.
            // Cada mecánica se activa en su fase; el cue vive desde ya para
            // que el mapeo sea completo (test de cobertura).
            case NOISE_EMITTED -> new SfxCue("noise_ping", 1f, 0.6f);
            case SURGE_WARNING -> SfxCue.of("surge_alarm");
            case SURGE_FIRED -> SfxCue.of("surge_burst");
            case LEADER_MARKED -> SfxCue.of("leader_ping");
            // El marca se levanta: el mismo ping, más grave y suave.
            case LEADER_CLEARED -> new SfxCue("leader_ping", 0.75f, 0.7f);
            // El barril es mayor que la trampa: misma explosión, más grave.
            case BARREL_EXPLODED -> new SfxCue("trap_explode", 0.85f, 1f);
            case DASH_USED -> SfxCue.of("dash_whoosh");
            case AWARDS_COMPUTED -> SfxCue.of("awards");
        };
    }

    /**
     * Variante de SFX por tipo de bonus (V6, decisión de F4 fase 1(c)): el
     * evento de red llega con el tipo y cada bonus suena con su carácter —
     * vida cálida, propulsor veloz, supercargador contundente, camuflaje
     * esquivo. Un código desconocido (o -1, «no aplica») cae al bonus
     * genérico.
     *
     * @param bonusType código de tipo ({@link Bonus#CODE_HEALTH}..{@link
     *                  Bonus#CODE_CAMOUFLAGE}, o -1)
     * @return la cue del tipo
     */
    public static SfxCue bonusCue(int bonusType) {
        return switch (bonusType) {
            case Bonus.CODE_HEALTH -> SfxCue.of("bonus_health");
            case Bonus.CODE_BOOSTER -> SfxCue.of("bonus_booster");
            case Bonus.CODE_SUPERCHARGER -> SfxCue.of("bonus_supercharger");
            case Bonus.CODE_CAMOUFLAGE -> SfxCue.of("bonus_camouflage");
            default -> SfxCue.of("bonus");
        };
    }

    /**
     * Cue de un evento de dominio (modo solo): espejo uno a uno de
     * {@link #eventCue} — mismo mapeo para los dos modos.
     *
     * @param event evento del {@code World}
     * @param carried cristales que carga el héroe local (pitch, S8)
     * @return la cue, o {@code null} si es silencioso por diseño (o un
     *          evento futuro aún sin mapear)
     */
    public static SfxCue domainCue(GameEvent event, int carried) {
        return switch (event) {
            case HeroDamaged d -> SfxCue.of("hit");
            case AbilityUsed a -> a.type() == AbilityType.PIERCING_SHOT
                    ? SfxCue.of("pierce_shot")
                    : a.type() == AbilityType.TANK_SHIELD
                            ? new SfxCue("shield_on", 1f, 0.9f)
                            : SfxCue.of("ability");
            case BlockDestroyed d -> SfxCue.of("block_break");
            case WallRejected w -> new SfxCue("hit", 0.8f, 0.7f);
            case CrystalSpawned c -> new SfxCue("crystal_spawn", 1f, 0.35f);
            case CrystalPicked c -> new SfxCue("crystal_pickup", pickupPitch(carried), 0.9f);
            case HeroDied d -> SfxCue.of("death");
            case HeroRespawned r -> new SfxCue("respawn", 1f, 0.9f);
            case CrystalDropped d -> new SfxCue("crystal_drop", 1f, 0.8f);
            case CrystalDeposited d -> SfxCue.of("deposit");
            case GuardAlerted g -> SfxCue.of("guard_alert");
            case GuardLostTarget g -> new SfxCue("guard_lost", 1f, 0.8f);
            case TrapPlaced t -> new SfxCue("trap_place", 1f, 0.9f);
            case TrapExploded t -> SfxCue.of("trap_explode");
            case WallPlaced w -> new SfxCue("ability", 1f, 0.9f);
            case BonusSpawned b -> null;
            // V6: misma variante por tipo que en el mapeo de red (espejo).
            case BonusPicked b -> bonusCue(b.bonusType());
            case CountdownStarted c -> SfxCue.of("final_alarm");
            case CountdownCancelled c -> new SfxCue("guard_lost", 1.1f, 0.7f);
            case SuddenDeathStarted s -> new SfxCue("final_alarm", 0.9f, 1f);
            default -> null; // eventos futuros: sin sonido hasta mapearlos
        };
    }

    /**
     * Pitch de la recogida de cristales (S8): +6 % por cristal cargado,
     * con tope en 12 (+72 %) para no dispararse con inventarios llenos.
     *
     * @param carried cristales en el inventario tras la recogida
     * @return pitch para {@link com.badlogic.gdx.audio.Sound} (≥ 1)
     */
    public static float pickupPitch(int carried) {
        int c = Math.min(Math.max(carried, 0), 12);
        return 1f + 0.06f * c;
    }
}