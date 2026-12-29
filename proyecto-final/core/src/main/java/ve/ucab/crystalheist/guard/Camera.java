package ve.ucab.crystalheist.guard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.event.GuardAlerted;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Cámara de seguridad (F4 M7, doc 16 §M7): fija en la casilla de un muro,
 * con un cono de 120° (semiancho {@value
 * GameConfig#CAMERA_CONE_HALF_ANGLE_DEGREES}°) y alcance
 * de {@value GameConfig#CAMERA_RANGE} casillas que <b>gira</b> de forma
 * continua a {@value GameConfig#CAMERA_ROTATE_SPEED_DEGREES}°/s. Al detectar
 * un héroe <b>alerta a los 2 guardias vivos más cercanos</b> a la posición
 * del héroe: pasan a Búsqueda hacia él (la cámara no persigue ni daña).
 *
 * <p>No es un {@link Guard}: no se mueve, no tiene HP (está sobre un muro
 * indestructible) y no golpea —solo alerta—. Desde el inicio de la partida;
 * el generador la coloca en muros con al menos un vecino de piso (va al
 * final de la lista de colocación por su dificultad de validación, doc 16
 * §M7). Reusa el patrón de alerta de los guardias: el evento {@link
 * GuardAlerted} (signo «!» del cliente) y el crédito «guardias atraídos» de
 * M8 («El Cebo», {@link Hero#addGuardAttracted()}).</p>
 *
 * <p>Tras una detección espera {@value
 * GameConfig#CAMERA_ALERT_COOLDOWN_SECONDS} s antes de volver a alertar
 * (decisión de F4 fase 9: sin espera, un héroe dentro del cono re-alertaría
 * cada tick). La detección exige línea de vista libre (los muros bloquean,
 * mismo criterio que el brillo de 05 §3) y descarta héroes camuflados
 * (RF-20), muertos o invulnerables.</p>
 */
public final class Camera {

    /** Tolerancia para tratar «encima de la cámara» como detectado. */
    private static final float DIST_EPS = 0.01f;

    /** Coseno del semiancho del cono ({@value GameConfig#CAMERA_CONE_HALF_ANGLE_DEGREES}°). */
    private static final float CONE_COS =
            (float) Math.cos(Math.toRadians(GameConfig.CAMERA_CONE_HALF_ANGLE_DEGREES));

    /** Máximo de guardias alertados por detección (doc 16 §M7: «los 2 más cercanos»). */
    private static final int ALERT_LIMIT = 2;

    private final int id;
    private final Vec2 position;
    private float angleDegrees;
    private float alertCooldown;

    /**
     * @param id       identificador (los asigna el {@link World})
     * @param position centro de la casilla de muro (coordenadas continuas)
     */
    public Camera(int id, Vec2 position) {
        this.id = id;
        this.position = position;
    }

    /** @return id de la cámara. */
    public int id() {
        return id;
    }

    /** @return centro de la casilla de muro donde está montada. */
    public Vec2 position() {
        return position;
    }

    /**
     * @return ángulo del eje del cono en grados ({@code [0, 360)}, 0 = este,
     *         crece hacia el sur —coordenadas de pantalla—); lo manda el
     *         {@code Snapshot} para que el cliente gire el cono.
     */
    public float angleDegrees() {
        return angleDegrees;
    }

    /**
     * Paso de la cámara del tick: gira el cono y, si la espera ya venció,
     * busca un héroe en el cono y alerta a los guardias cercanos. Lo llama
     * el {@link World} (un solo hilo toca el mundo, regla de oro 2).
     *
     * @param dt    segundos del tick
     * @param world el mundo (héroes, guardias y retícula viva)
     */
    public void update(float dt, World world) {
        angleDegrees = (angleDegrees + GameConfig.CAMERA_ROTATE_SPEED_DEGREES * dt) % 360f;
        if (alertCooldown > 0f) {
            alertCooldown = Math.max(0f, alertCooldown - dt);
            return; // gira, pero no re-alerta (espera de detección)
        }
        Hero target = detectHero(world);
        if (target == null) {
            return;
        }
        alertNearestGuards(target, world);
        alertCooldown = GameConfig.CAMERA_ALERT_COOLDOWN_SECONDS;
    }

    /**
     * Héroe detectado por el cono: el más cercano dentro del alcance, del
     * cono de {@value GameConfig#CAMERA_CONE_HALF_ANGLE_DEGREES}° y con
     * línea de vista libre. El orden de la lista de héroes es el de registro
     * (determinista, regla de oro 4).
     *
     * @param world el mundo
     * @return el héroe detectado, o {@code null} si el cono no ve ninguno
     */
    private Hero detectHero(World world) {
        Vec2 facing = facing();
        Hero best = null;
        float bestDistance = Float.MAX_VALUE;
        for (Hero hero : world.heroes()) {
            if (hero.isCamouflaged() || !hero.isAlive() || hero.isInvulnerable()) {
                continue;
            }
            Vec2 to = hero.position().minus(position());
            float d = to.length();
            if (d > GameConfig.CAMERA_RANGE) {
                continue;
            }
            if (d > DIST_EPS && !withinCone(facing, to)) {
                continue;
            }
            if (world.wallsBetween(position(), hero.position()) != 0) {
                continue; // el muro bloquea la vista (05 §3)
            }
            if (best == null || d < bestDistance) {
                best = hero;
                bestDistance = d;
            }
        }
        return best;
    }

    /**
     * Alerta a los {@value #ALERT_LIMIT} guardias vivos más cercanos a la
     * posición del héroe detectado (doc 16 §M7): pasan a Búsqueda hacia ese
     * punto ({@link Guard#alertTo}) y el héroe acredita «guardias atraídos»
     * por cada uno (M8, «El Cebo» — misma fuente que {@link
     * Guard#startChase}: el evento {@link GuardAlerted}).
     *
     * @param target héroe detectado por el cono
     * @param world  el mundo (guardias y eventos)
     */
    private void alertNearestGuards(Hero target, World world) {
        List<Guard> alive = new ArrayList<>();
        for (Guard guard : world.guards()) {
            if (guard.isAlive() && !guard.isDead()) {
                alive.add(guard);
            }
        }
        // Orden determinista: distancia y, en empate, orden de registro
        // (List#sort es estable).
        alive.sort(Comparator.comparingDouble(
                guard -> guard.position().distanceTo(target.position())));
        int limit = Math.min(ALERT_LIMIT, alive.size());
        for (int i = 0; i < limit; i++) {
            Guard guard = alive.get(i);
            guard.alertTo(target.position());
            target.addGuardAttracted();
            world.emitEvent(new GuardAlerted(guard.id(), target.id()));
        }
    }

    /** @return la dirección unitaria del eje del cono (ángulo → vector). */
    private Vec2 facing() {
        double rad = Math.toRadians(angleDegrees);
        return new Vec2((float) Math.cos(rad), (float) Math.sin(rad));
    }

    /**
     * ¿La dirección al objetivo cae dentro del cono alrededor del eje? Por
     * producto escalar (mismo criterio que {@link VisionSensor}): el coseno
     * del ángulo entre ambas debe ser ≥ {@value #CONE_COS}.
     */
    private static boolean withinCone(Vec2 facing, Vec2 toTarget) {
        float len = toTarget.length();
        if (len <= 0f) {
            return true;
        }
        float cos = (facing.x() * toTarget.x() + facing.y() * toTarget.y()) / len;
        return cos >= CONE_COS;
    }
}