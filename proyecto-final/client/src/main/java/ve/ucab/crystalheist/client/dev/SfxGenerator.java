package ve.ucab.crystalheist.client.dev;

import java.nio.file.Path;
import java.nio.file.Paths;
import ve.ucab.crystalheist.client.MusicSynth;
import ve.ucab.crystalheist.client.SfxSynth;
import ve.ucab.crystalheist.client.WavWriter;

/**
 * Herramienta de desarrollo: genera los SFX (F1 + catálogo F4 del doc
 * {@code 06} §6.2) y las pistas de música (F4, doc {@code 06} §6.3) como
 * WAV 16-bit mono 44100 a partir de {@link SfxSynth} y {@link MusicSynth},
 * en {@code sfx/} y {@code music/} bajo la raíz de recursos.
 *
 * <p>Uso: compilar y correr una vez (o después de cambiar la síntesis):
 * <pre>java -cp client/target/classes ve.ucab.crystalheist.client.dev.SfxGenerator client/src/main/resources</pre>
 * Los nombres generados son los de {@code SfxMap.SFX_NAMES} (test de
 * integridad: toda cue mapeada tiene su WAV). Cada WAV lleva su fila en
 * {@code CREDITS.md}.
 */
public final class SfxGenerator {

    /** Tasa de muestreo de los SFX (idéntica al beep del spike F0). */
    public static final int SAMPLE_RATE = 44100;

    private SfxGenerator() {
    }

    /**
     * Genera los WAV de efectos ({@code sfx/}) y música ({@code music/}) en el
     * directorio de recursos (o el primero de {@code args}). Es una herramienta
     * de desarrollo: se corre una vez o tras cambiar la síntesis; cada WAV
     * lleva su fila en {@code CREDITS.md}.
     *
     * @param args opcional: directorio raíz de recursos (por defecto
     *             {@code client/src/main/resources})
     */
    public static void main(String[] args) {
        Path root = args.length > 0
                ? Paths.get(args[0])
                : Paths.get("client/src/main/resources");
        Path sfxDir = root.resolve("sfx");
        Path musicDir = root.resolve("music");
        try {
            java.nio.file.Files.createDirectories(sfxDir);
            java.nio.file.Files.createDirectories(musicDir);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }

        // Interfaz
        write(sfxDir, "ui_hover", SfxSynth.uiHover(SAMPLE_RATE));
        write(sfxDir, "ui_click", SfxSynth.uiClick(SAMPLE_RATE));
        write(sfxDir, "ready", SfxSynth.ready(SAMPLE_RATE));
        write(sfxDir, "count_tick", SfxSynth.countTick(SAMPLE_RATE));
        write(sfxDir, "match_start", SfxSynth.matchStart(SAMPLE_RATE));
        write(sfxDir, "victory", SfxSynth.victory(SAMPLE_RATE));
        write(sfxDir, "defeat", SfxSynth.defeat(SAMPLE_RATE));
        // Héroes
        write(sfxDir, "shoot", SfxSynth.shoot(SAMPLE_RATE));
        write(sfxDir, "hit", SfxSynth.hit(SAMPLE_RATE));
        write(sfxDir, "death", SfxSynth.death(SAMPLE_RATE));
        write(sfxDir, "respawn", SfxSynth.respawn(SAMPLE_RATE));
        write(sfxDir, "shield_on", SfxSynth.shieldOn(SAMPLE_RATE));
        // Vida crítica (A11, loop de latido)
        write(sfxDir, "heartbeat", SfxSynth.heartbeat(SAMPLE_RATE));
        write(sfxDir, "pierce_shot", SfxSynth.pierceShot(SAMPLE_RATE));
        write(sfxDir, "trap_place", SfxSynth.trapPlace(SAMPLE_RATE));
        write(sfxDir, "trap_explode", SfxSynth.trapExplode(SAMPLE_RATE));
        write(sfxDir, "ability", SfxSynth.ability(SAMPLE_RATE));
        // Cristales
        write(sfxDir, "crystal_spawn", SfxSynth.crystalSpawn(SAMPLE_RATE));
        write(sfxDir, "crystal_pickup", SfxSynth.crystalPickup(SAMPLE_RATE));
        write(sfxDir, "crystal_drop", SfxSynth.crystalDrop(SAMPLE_RATE));
        write(sfxDir, "deposit", SfxSynth.deposit(SAMPLE_RATE));
        // Bonus (genérico + las cuatro variantes del contrato V6)
        write(sfxDir, "bonus", SfxSynth.bonus(SAMPLE_RATE));
        write(sfxDir, "bonus_health", SfxSynth.bonusHealth(SAMPLE_RATE));
        write(sfxDir, "bonus_booster", SfxSynth.bonusBooster(SAMPLE_RATE));
        write(sfxDir, "bonus_supercharger", SfxSynth.bonusSupercharger(SAMPLE_RATE));
        write(sfxDir, "bonus_camouflage", SfxSynth.bonusCamouflage(SAMPLE_RATE));
        // Guardias
        write(sfxDir, "guard_alert", SfxSynth.guardAlert(SAMPLE_RATE));
        write(sfxDir, "guard_chase", SfxSynth.guardChase(SAMPLE_RATE));
        write(sfxDir, "guard_lost", SfxSynth.guardLost(SAMPLE_RATE));
        // Mapa
        write(sfxDir, "block_break", SfxSynth.blockBreak(SAMPLE_RATE));
        write(sfxDir, "core_hum", SfxSynth.coreHum(SAMPLE_RATE));
        write(sfxDir, "final_alarm", SfxSynth.finalAlarm(SAMPLE_RATE));
        // Eventos M1-M9 del contrato V6 (doc 16 §6)
        write(sfxDir, "noise_ping", SfxSynth.noisePing(SAMPLE_RATE));
        write(sfxDir, "surge_alarm", SfxSynth.surgeAlarm(SAMPLE_RATE));
        write(sfxDir, "surge_burst", SfxSynth.surgeBurst(SAMPLE_RATE));
        write(sfxDir, "leader_ping", SfxSynth.leaderPing(SAMPLE_RATE));
        write(sfxDir, "dash_whoosh", SfxSynth.dashWhoosh(SAMPLE_RATE));
        write(sfxDir, "awards", SfxSynth.awards(SAMPLE_RATE));

        // Música (doc 06 §6.3: menú, partida y capa de cuenta final)
        WavWriter.writeOrThrow(musicDir.resolve("menu_loop.wav"),
                MusicSynth.menuLoop(SAMPLE_RATE), SAMPLE_RATE);
        WavWriter.writeOrThrow(musicDir.resolve("match_loop.wav"),
                MusicSynth.matchLoop(SAMPLE_RATE), SAMPLE_RATE);
        WavWriter.writeOrThrow(musicDir.resolve("final_loop.wav"),
                MusicSynth.finalLoop(SAMPLE_RATE), SAMPLE_RATE);

        System.out.println("Audio generado en " + root.toAbsolutePath()
                + " (sfx/ y music/)");
    }

    private static void write(Path dir, String name, short[] samples) {
        WavWriter.writeOrThrow(dir.resolve(name + ".wav"), samples, SAMPLE_RATE);
    }
}