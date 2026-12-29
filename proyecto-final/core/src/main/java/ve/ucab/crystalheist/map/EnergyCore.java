package ve.ucab.crystalheist.map;

import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.event.SurgeFired;
import ve.ucab.crystalheist.event.SurgeWarning;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * El Núcleo de Energía (RF-10): generador periódico de cristales. Cada periodo
 * de <b>reloj de mundo</b> (regla de oro 5: temporizador con reloj inyectado)
 * libera un cristal cerca de su casilla, hasta el tope de cristales sueltos en
 * el mapa a la vez. El periodo y el tope los da {@link World#rules()} (las
 * reglas de balance de la partida, doc 16 §M3): con el mutador
 * {@link ve.ucab.crystalheist.rules.Mutator#FRENESI} los cristales salen más
 * rápido y hay más sueltos.
 *
 * <p><b>Sobrecarga (F4 M2, doc 16 §M2)</b>, detrás del interruptor
 * {@code surge} de {@link ve.ucab.crystalheist.rules.Features}: cada
 * {@value GameConfig#SURGE_INTERVAL_SECONDS} s (la primera a los
 * {@value GameConfig#SURGE_FIRST_SECONDS} s, máximo
 * {@value GameConfig#SURGE_MAX_PER_MATCH} por partida) el Núcleo se
 * «sobrecarga»: {@value GameConfig#SURGE_WARNING_SECONDS} s antes suena el
 * aviso ({@link SurgeWarning}: banner + luz roja + sirena en el cliente), al
 * vencer dispara la ráfaga ({@link SurgeFired} + {@value
 * GameConfig#SURGE_BURST_CRYSTALS} cristales alrededor —no cuentan para el
 * tope de sueltos—) y todos los guardias pasan a Búsqueda hacia el centro.
 * «Durante el aviso, elegir ir o no ir es la decisión» (doc 16 §M2).</p>
 *
 * <p>La dispersión de la posición usa el {@link java.util.Random} inyectado
 * del mundo (determinismo con semilla, regla de oro 4): la misma semilla
 * produce la misma secuencia de cristales. El {@code World} crea un núcleo
 * solo si el mapa tiene casilla de Núcleo (los mapas de test sin {@code C}
 * no generan cristales ni sobrecargas).</p>
 */
public final class EnergyCore {

    private final Vec2 center;
    private final int coreCol;
    private final int coreRow;
    private float elapsedSeconds;
    /** Sobrecargas disparadas ya (tope {@value GameConfig#SURGE_MAX_PER_MATCH}). */
    private int surgeCount;
    /** Reloj de mundo (s) de la próxima sobrecarga (avisa 5 s antes). */
    private float nextSurgeSeconds = GameConfig.SURGE_FIRST_SECONDS;
    /** {@code true} si el aviso de la próxima sobrecarga ya sonó. */
    private boolean surgeWarningIssued;

    /**
     * @param coreCell casilla del Núcleo (coordenadas de casilla enteras)
     */
    public EnergyCore(Vec2 coreCell) {
        this.center = new Vec2(coreCell.x() + 0.5f, coreCell.y() + 0.5f);
        this.coreCol = (int) Math.floor(coreCell.x());
        this.coreRow = (int) Math.floor(coreCell.y());
    }

    /** @return el centro de la casilla del Núcleo, en casillas flotantes. */
    public Vec2 center() {
        return center;
    }

    /**
     * Avanza el temporizador del Núcleo. Al vencer el periodo libera un
     * cristal si hay sitio (menos del tope de sueltos <b>que ocupan plaza</b>:
     * los de sobrecarga no cuentan, F4 M2). Con el tope lleno el temporizador
     * se queda "listo" (no crece sin límite): el cristal pendiente sale en el
     * primer tick con hueco. También corre el reloj de la sobrecarga (M2). Lo
     * llama {@link World#tick} (paso 7 del orden fijo, doc 02 §8).
     *
     * @param dt    duración del tick en segundos
     * @param world el mundo (registra el cristal, emite el evento y aporta
     *              el {@link java.util.Random} de la partida)
     */
    public void tick(float dt, World world) {
        elapsedSeconds += dt;
        float spawnSeconds = world.rules().crystalSpawnSeconds();
        if (elapsedSeconds < spawnSeconds) {
            tickSurge(world); // el reloj de sobrecarga corre siempre
            return;
        }
        if (world.looseCrystalCountExcludingSurge() >= world.rules().maxLooseCrystals()) {
            elapsedSeconds = spawnSeconds;
            tickSurge(world);
            return;
        }
        elapsedSeconds = 0f;
        world.spawnCrystal(scatterPosition(world));
        tickSurge(world);
    }

    /**
     * Reloj de la sobrecarga (F4 M2, doc 16 §M2): con el interruptor
     * {@code surge} apagado no corre (PDF exacto). Agota el tope de
     * {@value GameConfig#SURGE_MAX_PER_MATCH} por partida; el aviso suena una
     * vez ({@value GameConfig#SURGE_WARNING_SECONDS} s antes) y al vencer el
     * intervalo la ráfaga sale, los guardias van al Núcleo y el reloj se
     * rearmá al siguiente intervalo.
     *
     * @param world el mundo (reloj, eventos, guardias y cristales)
     */
    private void tickSurge(World world) {
        if (!world.features().surge()
                || surgeCount >= GameConfig.SURGE_MAX_PER_MATCH) {
            return;
        }
        float now = world.now();
        if (!surgeWarningIssued
                && now >= nextSurgeSeconds - GameConfig.SURGE_WARNING_SECONDS) {
            surgeWarningIssued = true;
            world.emitEvent(new SurgeWarning((int) GameConfig.SURGE_WARNING_SECONDS));
        }
        if (now < nextSurgeSeconds) {
            return;
        }
        surgeWarningIssued = false;
        surgeCount++;
        nextSurgeSeconds += GameConfig.SURGE_INTERVAL_SECONDS;
        world.emitEvent(new SurgeFired());
        burstCrystals(world);
        // «Todos los guardias pasan a Búsqueda hacia el Núcleo» (doc 16 §M2):
        // alarma global, ignora la espera de ruidos de cada guardia.
        world.alertGuardsToPoint(center);
    }

    /**
     * Ráfaga de la sobrecarga (F4 M2): {@value GameConfig#SURGE_BURST_CRYSTALS}
     * cristales alrededor del Núcleo —en las casillas adyacentes ortogonales
     * que sean transitables; el resto cae al centro con dispersión (nunca
     * dentro de un muro)—. No cuentan para el tope de sueltos
     * ({@link ve.ucab.crystalheist.item.Crystal#isSurge()}). Orden fijo
     * N→E→S→O (determinismo, regla de oro 4).
     *
     * <p><b>M5 (F4, doc 16 §M5)</b>: con el flag {@code bigCrystal} prendido
     * el <b>primer</b> cristal de la ráfaga es el mayor (vale y pesa 3,
     * {@link Crystal#markMayor()}); el orden N→E→S→O lo hace determinista.
     * Con el flag apagado la ráfaga es idéntica a la del PDF.</p>
     *
     * @param world el mundo (registra los cristales y aporta el Random)
     */
    private void burstCrystals(World world) {
        int[][] offsets = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        int placed = 0;
        boolean mayorPendiente = world.features().bigCrystal();
        for (int[] offset : offsets) {
            if (placed >= GameConfig.SURGE_BURST_CRYSTALS) {
                break;
            }
            int col = coreCol + offset[0];
            int row = coreRow + offset[1];
            if (world.isWalkable(col, row)) {
                Crystal crystal = world.spawnSurgeCrystal(new Vec2(col + 0.5f, row + 0.5f));
                if (mayorPendiente) {
                    crystal.markMayor();
                    mayorPendiente = false;
                }
                placed++;
            }
        }
        // Si faltan casillas transitables, el resto sale en el centro del
        // Núcleo con dispersión (como el spawner normal: nunca en un muro).
        while (placed < GameConfig.SURGE_BURST_CRYSTALS) {
            Crystal crystal = world.spawnSurgeCrystal(scatterPosition(world));
            if (mayorPendiente) {
                crystal.markMayor();
                mayorPendiente = false;
            }
            placed++;
        }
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
