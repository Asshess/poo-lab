package ve.ucab.crystalheist.hero;

import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.ability.TankShield;
import ve.ucab.crystalheist.model.Rect;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;
import ve.ucab.crystalheist.rules.MatchRules;

/**
 * Tanque (RF-06b): lento y resistente; su habilidad es el escudo temporal
 * con embestida ({@link TankShield}).
 *
 * <p>Durante la embestida, los bloques destructibles que estén en el camino
 * se rompen al contacto (tarea 1.6): se quitan antes de resolver el
 * movimiento del tick, de modo que el tanque los atraviesa.</p>
 */
public final class Tank extends Hero {

    /**
     * Crea el héroe con las reglas estándar (sin mutador).
     *
     * @param id identificador único en la partida
     * @param name nombre visible del jugador
     * @param position casilla de aparición
     */
    public Tank(int id, String name, Vec2 position) {
        super(id, name, HeroClass.TANK, position, new TankShield());
    }

    /**
     * Crea el héroe con las reglas de balance de la partida (Strategy del
     * mutador, doc 16 §M3).
     *
     * @param id identificador único en la partida
     * @param name nombre visible del jugador
     * @param position casilla de aparición
     * @param rules reglas de balance (cadencia, cooldowns, brillo, peso y velocidad)
     */
    public Tank(int id, String name, Vec2 position, MatchRules rules) {
        super(id, name, HeroClass.TANK, position, new TankShield(), rules);
    }

    /**
     * Durante la embestida, los bloques destructibles del camino se rompen al
     * contacto y se le acreditan al Tanque (S10); el resto del movimiento lo
     * resuelve {@code super.update}.
     *
     * @param dt duración del tick en segundos
     * @param world mundo de la partida
     */
    @Override
    public void update(float dt, World world) {
        if (isCharging()) {
            Vec2 direction = moveIntent();
            if (direction.length() > 0f) {
                // La sonda de la embestida usa la misma velocidad efectiva que
                // el movimiento (speedMultiplier + el speedMul del mutador),
                // así el alcance de rotura coherente con lo rápido que va.
                float speed = baseSpeed() * speedMultiplier() * world.rules().speedMul();
                Vec2 step = direction.normalized().times(speed * dt);
                Vec2 target = position().plus(step);
                float s = GameConfig.HERO_SIZE;
                Rect probe = new Rect(target.x() - s / 2f, target.y() - s / 2f, s, s);
                // S10 (F4 fase 5): los bloques que atraviesa la embestida
                // se le acreditan al Tanque.
                world.breakDestructibleBlocksIn(probe, id());
            }
        }
        super.update(dt, world);
    }
}
