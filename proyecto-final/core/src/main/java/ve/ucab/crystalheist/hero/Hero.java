package ve.ucab.crystalheist.hero;

import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.model.Character;
import ve.ucab.crystalheist.model.Rect;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Héroe controlado por un jugador (RF-04…RF-06): comparte HP, movimiento y
 * colisión con la jerarquía {@link Character} y difiere solo en su clase y,
 * desde la fase 2 de F1, en su {@code SpecialAbility} (Strategy).
 *
 * <p>El movimiento sigue el diseño del doc 02 §8: el {@link World} aplica la
 * intención de movimiento guardada en {@link #moveIntent()} dentro de
 * {@link #update}, con colisión AABB resuelta por eje.</p>
 */
public abstract class Hero extends Character {

    private final HeroClass heroClass;
    private final String name;
    private Vec2 moveIntent = Vec2.ZERO;

    protected Hero(int id, String name, HeroClass heroClass, Vec2 position) {
        super(id, position, heroClass.maxHp(), heroClass.baseSpeed());
        this.heroClass = heroClass;
        this.name = name;
    }

    /** @return la clase del héroe (Tirador, Tanque o Saboteador). */
    public HeroClass heroClass() {
        return heroClass;
    }

    /** @return nombre del jugador que controla al héroe. */
    public String name() {
        return name;
    }

    /**
     * Dirección de movimiento pedida por el jugador, sin normalizar: el
     * {@link World} la normaliza para que la diagonal no sea más rápida que
     * el cardinal (tarea 1.4).
     */
    public Vec2 moveIntent() {
        return moveIntent;
    }

    /**
     * @param direction dirección pedida (componentes en −1..1) o
     *        {@link Vec2#ZERO} para detenerse
     */
    public void setMoveIntent(Vec2 direction) {
        this.moveIntent = direction;
    }

    @Override
    public Rect bounds() {
        float s = GameConfig.HERO_SIZE;
        return new Rect(position().x() - s / 2f, position().y() - s / 2f, s, s);
    }

    @Override
    public void update(float dt, World world) {
        if (!isAlive()) {
            return;
        }
        Vec2 direction = moveIntent();
        if (direction == Vec2.ZERO || direction.length() == 0f) {
            setVelocity(Vec2.ZERO);
            return;
        }
        Vec2 step = direction.normalized().times(baseSpeed() * dt);
        setPosition(world.resolveMovement(position(), step));
        setVelocity(direction.normalized().times(baseSpeed()));
    }
}
