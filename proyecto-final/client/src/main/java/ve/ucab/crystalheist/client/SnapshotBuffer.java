package ve.ucab.crystalheist.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.net.HeroState;
import ve.ucab.crystalheist.net.Snapshot;
import ve.ucab.crystalheist.model.Direction;

/**
 * Buffer de snapshots para la interpolación de entidades remotas (plan 04
 * §5): el cliente guarda los últimos snapshots (buffer de ~3, a 20 Hz son
 * ~150 ms de historia) y <b>dibuja el estado de hace un retardo
 * configurable</b> (100 ms por defecto) interpolando linealmente entre los
 * dos snapshots que lo acotan.
 *
 * <p>Los tiempos de llegada son los del reloj inyectado (el hilo de red
 * los captura al recibir cada {@link Snapshot}); no hay {@code
 * Math.random()} ni relojos ocultos, y la clase es thread-safe porque la
 * escribe el hilo de red y la lee el de render (regla 2 de
 * {@code AGENTS.md}: cada hilo su estado, con una puerta de entrada
 * mínima).</p>
 *
 * <p>Comportamiento con datos incompletos (los casos de los tests):</p>
 * <ul>
 *   <li>buffer vacío → {@link #sample} devuelve {@code null}</li>
 *   <li>snapshot perdido (hueco entre llegadas) → la interpolación cruza el
 *       hueco con el ratio real de tiempos: el movimiento queda más rápido
 *       en ese tramo, pero sin saltos discretos</li>
 *   <li>el tiempo de dibujo antes de la primera llegada o después de la
 *       última → se usa el snapshot más cercano sin extrapolar</li>
 * </ul>
 */
public final class SnapshotBuffer {

    /** Cuántos snapshots se conservan (~3, plan 04 §5). */
    public static final int CAPACITY = 3;

    /** Retardo de dibujo por defecto: 100 ms (plan 04 §5; configurable a 200). */
    public static final long DEFAULT_DRAW_DELAY_MILLIS = 100;

    /** Un snapshot con su momento de llegada (ms, reloj del cliente). */
    private record Entry(Snapshot snapshot, long arrivalMillis) {
    }

    private final Deque<Entry> entries = new ArrayDeque<>();

    /**
     * Añade un snapshot recién llegado (lo llama el hilo de red).
     *
     * @param snapshot el estado recibido
     * @param arrivalMillis momento de la llegada, reloj del cliente
     */
    public synchronized void add(Snapshot snapshot, long arrivalMillis) {
        entries.addLast(new Entry(snapshot, arrivalMillis));
        while (entries.size() > CAPACITY) {
            entries.removeFirst();
        }
    }

    /** @return true si no hay ningún snapshot todavía. */
    public synchronized boolean isEmpty() {
        return entries.isEmpty();
    }

    /**
     * Snapshot más reciente recibido (para la reconciliación de la
     * predicción local; la interpolación usa {@link #sample}).
     *
     * @return el último snapshot, o {@code null} si no ha llegado ninguno
     */
    public synchronized Snapshot latest() {
        Entry last = entries.peekLast();
        return last == null ? null : last.snapshot();
    }

    /**
     * Estado interpolado para dibujar: el mundo como estaba
     * {@code drawDelayMillis} atrás, interpola entre los snapshots que
     * acotan ese momento.
     *
     * @param nowMillis reloj del cliente (el del hilo de render)
     * @param drawDelayMillis retardo de dibujo (100 ms por defecto)
     * @return la muestra interpolada, o {@code null} si el buffer está vacío
     */
    public synchronized Sample sample(long nowMillis, long drawDelayMillis) {
        if (entries.isEmpty()) {
            return null;
        }
        long drawTime = nowMillis - drawDelayMillis;
        List<Entry> list = new ArrayList<>(entries);
        int indexA = -1; // el último con arrival <= drawTime
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).arrivalMillis() <= drawTime) {
                indexA = i;
            }
        }
        Entry a;
        Entry b;
        float ratio;
        if (indexA < 0) {
            // drawTime antes de la primera llegada: la primera, sin interpolar
            a = list.get(0);
            b = null;
            ratio = 0f;
        } else if (indexA >= list.size() - 1) {
            // drawTime después de la última llegada: la última, sin extrapolar
            a = list.get(indexA);
            b = null;
            ratio = 0f;
        } else {
            a = list.get(indexA);
            b = list.get(indexA + 1);
            long span = b.arrivalMillis() - a.arrivalMillis();
            ratio = span <= 0 ? 0f
                    : (float) (drawTime - a.arrivalMillis()) / (float) span;
        }
        Snapshot sa = a.snapshot();
        List<InterpolatedHero> heroes = new ArrayList<>(sa.heroes().size());
        for (Snapshot.SnapshotHero hero : sa.heroes()) {
            Snapshot.SnapshotHero later = b == null ? null : byId(b.snapshot().heroes(), hero.id());
            heroes.add(interpolate(hero, later, ratio));
        }
        List<InterpolatedProjectile> projectiles = new ArrayList<>(sa.projectiles().size());
        for (Snapshot.SnapshotProjectile projectile : sa.projectiles()) {
            Snapshot.SnapshotProjectile later = b == null ? null
                    : projectileById(b.snapshot().projectiles(), projectile.id());
            float x = projectile.xTenths() / 10f;
            float y = projectile.yTenths() / 10f;
            if (later != null) {
                x += (later.xTenths() / 10f - x) * ratio;
                y += (later.yTenths() / 10f - y) * ratio;
            }
            projectiles.add(new InterpolatedProjectile(projectile.id(), x, y, projectile.direction()));
        }
        // Los cristales no se interpolan: los sueltos están quietos y los
        // llevados siguen a su portador (el servidor los reubica); el dibujo
        // los toma del snapshot de referencia (Sample.reference()).
        return new Sample(heroes, projectiles, sa);
    }

    private static Snapshot.SnapshotHero byId(List<Snapshot.SnapshotHero> heroes, int id) {
        for (Snapshot.SnapshotHero hero : heroes) {
            if (hero.id() == id) {
                return hero;
            }
        }
        return null;
    }

    private static Snapshot.SnapshotProjectile projectileById(
            List<Snapshot.SnapshotProjectile> projectiles, int id) {
        for (Snapshot.SnapshotProjectile projectile : projectiles) {
            if (projectile.id() == id) {
                return projectile;
            }
        }
        return null;
    }

    private static InterpolatedHero interpolate(Snapshot.SnapshotHero base,
            Snapshot.SnapshotHero later, float ratio) {
        float x = base.xTenths() / 10f;
        float y = base.yTenths() / 10f;
        // Si el estado cambió entre los dos snapshots (p. ej. DEAD→ACTIVE
        // por un respawn, RF-17) la posición salta: no se interpola, sino
        // que el héroe «deslizaría» a través del mapa entre la muerte y el
        // spawn. Se usa la posición del snapshot base tal cual.
        if (later != null && later.state() == base.state()) {
            x += (later.xTenths() / 10f - x) * ratio;
            y += (later.yTenths() / 10f - y) * ratio;
        }
        return new InterpolatedHero(base.id(), x, y, base.hp(), base.alive(),
                base.state(), base.heroClass(), base.carried(), base.deposited(),
                base.respawnTicks());
    }

    /**
     * Héroe interpolado en unidades de casilla (X = columna, Y = fila).
     *
     * @param carried cristales que lleva (del snapshot base; no se interpola)
     * @param deposited cristales depositados (del snapshot base; no se interpola)
     * @param respawnTicks ticks de respawn si está muerto (del snapshot base)
     */
    public record InterpolatedHero(int id, float x, float y, int hp, boolean alive,
            HeroState state, HeroClass heroClass, int carried, int deposited,
            int respawnTicks) {
    }

    /** Proyectil interpolado en unidades de casilla. */
    public record InterpolatedProjectile(int id, float x, float y, Direction direction) {
    }

    /** Muestra interpolada: héroes y proyectiles, más el snapshot de referencia. */
    public record Sample(List<InterpolatedHero> heroes, List<InterpolatedProjectile> projectiles,
            Snapshot reference) {
    }
}
