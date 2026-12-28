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
 * <p>Los bonus suenan genéricos ({@code bonus}): el evento de red aún no
 * viaja con el tipo (llega con el protocolo V6, F4 fase 5); el nacimiento
 * es silencioso por diseño (lo marca el snapshot en el mapa y sonaría
 * spam).</p>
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
            "core_hum", "final_alarm");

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
            // Genérico hasta que el evento viaje con el tipo (V6, fase 5).
            case BONUS_PICKED -> SfxCue.of("bonus");
            case COUNTDOWN_STARTED -> SfxCue.of("final_alarm");
            case COUNTDOWN_CANCELLED -> new SfxCue("guard_lost", 1.1f, 0.7f);
            case SUDDEN_DEATH -> new SfxCue("final_alarm", 0.9f, 1f);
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
            case BonusPicked b -> SfxCue.of("bonus");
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