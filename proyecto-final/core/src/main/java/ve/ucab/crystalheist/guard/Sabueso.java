package ve.ucab.crystalheist.guard;

import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Sabueso (F4 M7, doc 16 §M7): guardia con variedad — <b>subclase</b> de
 * {@link Guard} (herencia y polimorfismo para el informe) con un sentido de
 * la detección distinto: <b>no ve</b> —no tiene cono—, detecta por
 * <b>ruido</b> (oye a ×{@value GameConfig#SABUESO_SENSE_RADIUS_MUL} del
 * radio, lo aplica {@link World#emitNoise} vía {@link #noiseSensitivity()})
 * y por el <b>brillo</b> del botín (×{@value
 * GameConfig#SABUESO_SENSE_RADIUS_MUL} del radio de brillo; el límite de
 * muros del brillo es el del guardia común, {@value
 * GameConfig#GUARD_GLOW_WALL_LIMIT}).
 *
 * <p>Rasgos de balance (doc 16 §M7): muy rápido en persecución ({@value
 * GameConfig#SABUESO_CHASE_SPEED} casillas/s), poco HP ({@value
 * GameConfig#SABUESO_MAX_HP}) y daño de contacto {@value
 * GameConfig#SABUESO_CONTACT_DAMAGE}. Patrulla y búsqueda a la velocidad del
 * guardia común: el sabueso es sigilo hasta que detecta —su «muy rápido» es
 * el salto con que llega—. Aparece pasados los
 * {@value GameConfig#SABUESO_AFTER_SECONDS} s de reloj de mundo (el
 * escalado de guardias lo respeta: mismo intervalo y tope, {@link
 * World#scaleGuards} interno).</p>
 *
 * <p>La máquina de estados es la misma de {@link Guard} (patrón State de 05
 * §2: {@link PatrolState}, {@link ChaseState}, {@link SearchState}): el
 * sabueso persigue y golpea igual, solo cambia <b>cómo detecta</b> y los
 * números de arriba —por eso los hooks son {@link #detectTarget}, {@link
 * #chaseSpeed}, {@link #contactDamage} y {@link #noiseSensitivity()}.</p>
 */
public final class Sabueso extends Guard {

    /** Tolerancia de desempate (en casillas) para «misma distancia». */
    private static final float DIST_EPS = 0.01f;

    /**
     * @param id        identificador (lo asigna el {@link World})
     * @param position  centro de la casilla de aparición
     * @param spawnCell punto de patrulla donde reaparece al morir (05 §5)
     * @param route     ruta de waypoints calculada desde el mapa (3.11)
     * @param map       el mapa (dimensiones del {@link PathFinder})
     */
    public Sabueso(int id, Vec2 position, Vec2 spawnCell, PatrolRoute route, WorldMap map) {
        super(id, position, spawnCell, route, map, GameConfig.SABUESO_MAX_HP);
    }

    /**
     * Detección del sabueso (doc 16 §M7): <b>solo brillo</b>, sin cono de
     * visión —no ve—— y con el radio del héroe multiplicado por ×{@value
     * GameConfig#SABUESO_SENSE_RADIUS_MUL}. Un héroe camuflado (RF-20),
     * muerto o invulnerable no se detecta (mismo criterio que {@link
     * VisionSensor}). Entre varios candidatos gana el más cercano y, a
     * distancia empatada, el de más cristales (05 §3, mismo desempate).
     *
     * <p>El ruido no pasa por aquí: {@link World#emitNoise} escala el radio
     * con {@link #noiseSensitivity()} y llama a {@link Guard#hearNoise}.</p>
     *
     * @param world el mundo (héroes y retícula viva)
     * @return el héroe detectado por brillo, o {@code null}
     */
    @Override
    Hero detectTarget(World world) {
        Hero best = null;
        float bestDistance = Float.MAX_VALUE;
        float senseRadius = GameConfig.SABUESO_SENSE_RADIUS_MUL;
        for (Hero hero : world.heroes()) {
            if (hero.isCamouflaged() || !hero.isAlive() || hero.isInvulnerable()) {
                continue;
            }
            float d = position().distanceTo(hero.position());
            boolean glows = d <= hero.detectRadius() * senseRadius
                    && world.wallsBetween(position(), hero.position())
                            <= GameConfig.GUARD_GLOW_WALL_LIMIT;
            if (!glows) {
                continue;
            }
            if (best == null || d < bestDistance - DIST_EPS
                    || (Math.abs(d - bestDistance) <= DIST_EPS
                            && hero.crystalCount() > best.crystalCount())) {
                best = hero;
                bestDistance = d;
            }
        }
        return best;
    }

    /** @return {@value GameConfig#SABUESO_CHASE_SPEED} casillas/s (doc 16 §M7). */
    @Override
    float chaseSpeed() {
        return GameConfig.SABUESO_CHASE_SPEED;
    }

    /** @return {@value GameConfig#SABUESO_CONTACT_DAMAGE} puntos (doc 16 §M7). */
    @Override
    int contactDamage() {
        return GameConfig.SABUESO_CONTACT_DAMAGE;
    }

    /** @return ×{@value GameConfig#SABUESO_SENSE_RADIUS_MUL} de oído (doc 16 §M7). */
    @Override
    public float noiseSensitivity() {
        return GameConfig.SABUESO_SENSE_RADIUS_MUL;
    }

    /** @return 1 = sabueso (el {@code Snapshot} lo pinta con su variante). */
    @Override
    public int kindCode() {
        return 1;
    }
}