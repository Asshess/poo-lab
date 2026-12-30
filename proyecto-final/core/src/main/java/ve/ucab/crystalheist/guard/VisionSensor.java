package ve.ucab.crystalheist.guard;

import java.util.List;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Detección de héroes por los guardias (RF-08, 05 §3): dos fuentes —
 * <b>cono de visión</b> (90°, alcance de {@link World#rules()} —base {@value
 * GameConfig#GUARD_VISION_RANGE} casillas, el mutador {@link
 * ve.ucab.crystalheist.rules.Mutator#OIDO_FINE} lo reduce a la mitad— con
 * línea de vista libre) y <b>brillo/destello</b> del botín ({@code dist ≤
 * detectRadius} del héroe con ≤ {@value GameConfig#GUARD_GLOW_WALL_LIMIT}
 * muros entre medias; el brillo no necesita cono). Un héroe se detecta si
 * cumple <b>cualquiera</b> de las dos.
 *
 * <p>No se detecta a un héroe camuflado (RF-20), muerto o invulnerable
 * (invulnerabilidad de spawn, RF-17, o los 0.5 s posteriores a un golpe de
 * guardia, 05 §6). Con varios candidatos, el guardia elige <b>el más
 * cercano</b> y desempata por <b>más cristales</b> (es más jugoso, 05 §3).</p>
 *
 * <p>La línea de vista y el conteo de muros viven en el {@link World} (no en
 * el {@code WorldMap} como sugiere el pseudocódigo de 05 §3) porque la
 * retícula <b>mutable</b> —bloques rotos y muros artificiales— es la del
 * mundo: un guardia ve a través de un bloque que ya romplieron.</p>
 */
public final class VisionSensor {

    /** Tolerancia de desempate (en casillas) para «misma distancia». */
    private static final float DIST_EPS = 0.01f;

    /** Coseno del semiancho del cono (45°): {@code cos(45°) ≈ 0.7071}. */
    private static final float CONE_COS =
            (float) Math.cos(Math.toRadians(GameConfig.GUARD_VISION_HALF_ANGLE_DEGREES));

    private VisionSensor() {
    }

    /**
     * ¿El guardia puede ver al héroe ahora mismo?
     *
     * @param guard el guardia (posición y mirada)
     * @param hero  el héroe candidato
     * @param world el mundo (retícula viva para la línea de vista)
     * @return true si está en el cono con línea de vista libre, o dentro
     *         del radio de brillo con ≤ 2 muros entre medias
     */
    public static boolean canSee(Guard guard, Hero hero, World world) {
        if (hero.isCamouflaged() || !hero.isAlive() || hero.isInvulnerable()) {
            return false;
        }
        float d = guard.position().distanceTo(hero.position());
        if (d <= DIST_EPS) {
            return true; // encima del guardia: detectado sí o sí
        }
        boolean inCone = d <= world.rules().guardVisionRange()
                && withinCone(guard.facing(), hero.position().minus(guard.position()))
                && world.hasLineOfSight(guard.position(), hero.position());
        boolean glows = d <= hero.detectRadius()
                && world.wallsBetween(guard.position(), hero.position())
                        <= GameConfig.GUARD_GLOW_WALL_LIMIT;
        return inCone || glows;
    }

    /**
     * Elige el objetivo entre los héroes que el guardia puede ver: el más
     * cercano, desempatabdo por más cristales (05 §3). El orden de la lista
     * de héroes es el de registro (determinista, regla de oro 4).
     *
     * @param guard  el guardia
     * @param heroes los héroes de la partida
     * @param world  el mundo
     * @return el héroe detectado, o {@code null} si no ve ninguno
     */
    public static Hero pickTarget(Guard guard, List<Hero> heroes, World world) {
        Hero best = null;
        float bestDistance = Float.MAX_VALUE;
        for (Hero hero : heroes) {
            if (!canSee(guard, hero, world)) {
                continue;
            }
            float d = guard.position().distanceTo(hero.position());
            if (best == null || d < bestDistance - DIST_EPS
                    || (Math.abs(d - bestDistance) <= DIST_EPS
                            && hero.crystalCount() > best.crystalCount())) {
                best = hero;
                bestDistance = d;
            }
        }
        return best;
    }

    /**
     * ¿La dirección al objetivo cae dentro del cono de 90° alrededor de la
     * mirada? Por producto escalar (sin {@code atan2}): el coseno del
     * ángulo entre ambas direcciones debe ser ≥ {@code cos(45°)}.
     */
    private static boolean withinCone(Vec2 facing, Vec2 toTarget) {
        float len = toTarget.length();
        if (len <= 0f) {
            return true;
        }
        Vec2 f = facing.normalized();
        float cos = (f.x() * toTarget.x() + f.y() * toTarget.y()) / len;
        return cos >= CONE_COS;
    }
}