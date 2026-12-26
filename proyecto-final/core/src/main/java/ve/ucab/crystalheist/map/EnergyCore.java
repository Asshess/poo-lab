package ve.ucab.crystalheist.map;

import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * El Núcleo de Energía (RF-10): generador periódico de cristales. Cada
 * {@link GameConfig#CRYSTAL_SPAWN_SECONDS} segundos de <b>reloj de mundo</b>
 * (regla de oro 5: temporizador con reloj inyectado) libera un cristal cerca
 * de su casilla, hasta {@link GameConfig#MAX_LOOSE_CRYSTALS} cristales
 * sueltos en el mapa a la vez.
 *
 * <p>La dispersión de la posición usa el {@link java.util.Random} inyectado
 * del mundo (determinismo con semilla, regla de oro 4): la misma semilla
 * produce la misma secuencia de cristales. El {@code World} crea un núcleo
 * solo si el mapa tiene casilla de Núcleo (los mapas de test sin {@code C}
 * no generan cristales).</p>
 */
public final class EnergyCore {

    private final Vec2 center;
    private float elapsedSeconds;

    /**
     * @param coreCell casilla del Núcleo (coordenadas de casilla enteras)
     */
    public EnergyCore(Vec2 coreCell) {
        this.center = new Vec2(coreCell.x() + 0.5f, coreCell.y() + 0.5f);
    }

    /** @return el centro de la casilla del Núcleo, en casillas flotantes. */
    public Vec2 center() {
        return center;
    }

    /**
     * Avanza el temporizador del Núcleo. Al vencer el periodo libera un
     * cristal si hay sitio (menos de {@link GameConfig#MAX_LOOSE_CRYSTALS}
     * sueltos). Con el tope lleno el temporizador se queda "listo" (no crece
     * sin límite): el cristal pendiente sale en el primer tick con hueco.
     * Lo llama {@link World#tick} (paso 7 del orden fijo, doc 02 §8).
     *
     * @param dt    duración del tick en segundos
     * @param world el mundo (registra el cristal, emite el evento y aporta
     *              el {@link java.util.Random} de la partida)
     */
    public void tick(float dt, World world) {
        elapsedSeconds += dt;
        if (elapsedSeconds < GameConfig.CRYSTAL_SPAWN_SECONDS) {
            return;
        }
        if (world.looseCrystalCount() >= GameConfig.MAX_LOOSE_CRYSTALS) {
            elapsedSeconds = GameConfig.CRYSTAL_SPAWN_SECONDS;
            return;
        }
        elapsedSeconds = 0f;
        world.spawnCrystal(scatterPosition(world));
    }

    /**
     * Posición de nacimiento con dispersión determinista dentro de la
     * casilla del Núcleo (para que los cristales apilados se distingan).
     */
    private Vec2 scatterPosition(World world) {
        float spread = GameConfig.CRYSTAL_SPAWN_SCATTER;
        float dx = (world.random().nextFloat() - 0.5f) * spread;
        float dy = (world.random().nextFloat() - 0.5f) * spread;
        return new Vec2(center.x() + dx, center.y() + dy);
    }
}
