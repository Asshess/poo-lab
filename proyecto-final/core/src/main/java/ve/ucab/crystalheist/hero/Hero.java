package ve.ucab.crystalheist.hero;

import java.util.List;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.ability.Cooldown;
import ve.ucab.crystalheist.ability.SpecialAbility;
import ve.ucab.crystalheist.event.AbilityUsed;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.item.Inventory;
import ve.ucab.crystalheist.model.Character;
import ve.ucab.crystalheist.model.Rect;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Héroe controlado por un jugador (RF-04…RF-06): comparte HP, movimiento y
 * colisión con la jerarquía {@link Character} y difiere en su clase y en su
 * {@link SpecialAbility} (Strategy, RF-06: cada subclase aporta la suya).
 *
 * <p>El movimiento sigue el diseño del doc 02 §8: el {@link World} aplica la
 * intención de movimiento guardada en {@link #moveIntent()} dentro de
 * {@link #update}, con colisión AABB resuelta por eje. El disparo primario
 * y la habilidad especial respetan sus cooldowns, que usan el reloj del
 * mundo (regla de oro 4).</p>
 */
public abstract class Hero extends Character {

    private final HeroClass heroClass;
    private final String name;
    private final SpecialAbility ability;
    private final Cooldown attackCooldown;
    private final Cooldown abilityCooldown;
    private final Inventory<Crystal> inventory = new Inventory<>();
    private Vec2 moveIntent = Vec2.ZERO;
    private Vec2 facing = new Vec2(1f, 0f);
    private float chargeSecondsLeft;
    /** Segundos de respawn restantes (> 0 mientras el héroe espera renacer). */
    private float respawnSecondsLeft;
    /** true desde que el {@link World} procesó la muerte hasta el respawn. */
    private boolean dead;
    /** Cristales llevados a la Zona de Escape (puntaje, RF-11). */
    private int depositedCount;
    /**
     * Camuflaje activo (RF-20): un héroe camuflado no lo detectan los
     * guardias (05 §3) y su brillo vale cero. Lo activa el bonus
     * CAMOUFLAGE de la fase 4 con su temporizador de 5 s; en fase 3 el
     * flag existe y {@code VisionSensor} lo consulta, pero ningún bonus
     * lo pone todavía.
     */
    private boolean camouflaged;

    protected Hero(int id, String name, HeroClass heroClass, Vec2 position,
            SpecialAbility ability) {
        super(id, position, heroClass.maxHp(), heroClass.baseSpeed());
        this.heroClass = heroClass;
        this.name = name;
        this.ability = ability;
        this.attackCooldown = new Cooldown(1f / heroClass.fireRate());
        this.abilityCooldown = new Cooldown(heroClass.abilityCooldownSeconds());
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
     * Dirección a la que mira el héroe: el último movimiento no nulo,
     * normalizado. Es la dirección del disparo y del objetivo de la
     * habilidad si el jugador no la elige explícitamente.
     */
    public Vec2 facing() {
        return facing;
    }

    /**
     * Dirección de movimiento pedida por el jugador, sin normalizar: el
     * {@link World} la normaliza para que la diagonal no sea más rápida que
     * el cardinal (tarea 1.4). Un movimiento no nulo también actualiza la
     * mirada.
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
        if (direction.length() > 0f) {
            facing = direction.normalized();
        }
    }

    /**
     * Recoge un cristal al inventario (RF-11): lo llama el {@link World} al
     * resolver la colisión de recogida. La cantidad portée pesa (reduce la
     * velocidad) y brilla (aumenta el radio de detección de los guardias).
     *
     * @param crystal el cristal recogido
     */
    public void pickUp(Crystal crystal) {
        inventory.add(crystal);
    }

    /** @return cristales en el inventario. */
    public int crystalCount() {
        return inventory.count();
    }

    /**
     * Vacía el inventario y devuelve lo que contenía, en orden de entrada
     * (lo usan el derrame por muerte —RF-14— y el depósito en la Zona de
     * Escape —RF-11—; el {@link World} reubica o retira cada cristal).
     *
     * @return los cristales que había, en orden
     */
    public List<Crystal> drainInventory() {
        return inventory.drainAll();
    }

    /** @return cristales depositados en la Zona de Escape (puntaje, RF-11). */
    public int depositedCount() {
        return depositedCount;
    }

    /**
     * Suma cristales al puntaje depositado (lo llama el {@link World} al
     * resolver un depósito en la Zona de Escape).
     *
     * @param count cuántos cristales se depositaron
     */
    public void addDeposited(int count) {
        this.depositedCount += count;
    }

    /** @return true si el héroe murió y espera el respawn (fase 2, RF-17). */
    public boolean isDead() {
        return dead;
    }

    /** @return segundos de respawn restantes (0 si está vivo o renació). */
    public float respawnSecondsLeft() {
        return respawnSecondsLeft;
    }

    /**
     * Marca la muerte procesada: arranca la cuenta de respawn
     * ({@link GameConfig#RESPAWN_SECONDS}). Lo llama el {@link World} una
     * sola vez, en el tick en que el HP llegó a 0.
     */
    public void beginDeath() {
        this.dead = true;
        this.respawnSecondsLeft = GameConfig.RESPAWN_SECONDS;
    }

    /**
     * Termina la espera de respawn (el {@link World} ya restauró el HP,
     * reubicó al Spawn Point y otorgó la invulnerabilidad de spawn,
     * {@link GameConfig#SPAWN_INVULNERABLE_SECONDS}).
     */
    public void finishDeath() {
        this.dead = false;
        this.respawnSecondsLeft = 0f;
    }

    /**
     * Radio de brillo del héroe (RF-13): {@code 1.5 + 0.35 * n} casillas;
     * crece con el botín y lo delata. Los guardias lo usarán para detectar
     * (fase 3) y el cliente lo dibuja como halo. Con camuflaje activo
     * (RF-20) vale cero: el héroe queda oculto.
     */
    public float glowRadius() {
        return camouflaged ? 0f : GameConfig.glowRadius(crystalCount());
    }

    /**
     * Radio de detección de los guardias (RF-13, {@code 01} §4.3):
     * {@code 4.0 + 0.5 * n} casillas. Con camuflaje activo (RF-20) vale
     * cero: el héroe no delata su brillo.
     */
    public float detectRadius() {
        return camouflaged ? 0f : GameConfig.detectRadius(crystalCount());
    }

    /** @return true si el héroe está camuflado (RF-20; lo activa el bonus de la fase 4). */
    public boolean isCamouflaged() {
        return camouflaged;
    }

    /**
     * Activa o desactiva el camuflaje (RF-20). Lo llama el bonus
     * CAMOUFLAGE (fase 4) con su temporizador; los guardias no detectan
     * héroes camuflados (05 §3).
     *
     * @param camouflaged true para camuflarse
     */
    public void setCamouflaged(boolean camouflaged) {
        this.camouflaged = camouflaged;
    }

    /**
     * Multiplicador de velocidad por embestida activa (1 sin embestida;
     * {@link GameConfig#CHARGE_SPEED_MULT} durante la del Tanque).
     */
    public float speedMultiplier() {
        return isCharging() ? GameConfig.CHARGE_SPEED_MULT : 1f;
    }

    /** @return true si la embestida sigue activa. */
    public boolean isCharging() {
        return chargeSecondsLeft > 0f;
    }

    /**
     * Inicia la embestida (la habilidad del Tanque).
     *
     * @param seconds duración en segundos
     */
    public void setCharge(float seconds) {
        this.chargeSecondsLeft = seconds;
    }

    /**
     * Cooldown del disparo primario (el HUD lo dibuja con
     * {@link #attackCooldown()}).
     */
    public Cooldown attackCooldown() {
        return attackCooldown;
    }

    /**
     * Cooldown de la habilidad especial.
     */
    public Cooldown abilityCooldown() {
        return abilityCooldown;
    }

    /**
     * Reserva la cadencia del disparo primario si permite el cooldown.
     *
     * @param now tiempo actual del mundo en segundos
     * @return true si el disparo está permitido
     */
    public boolean tryBeginAttack(float now) {
        if (!attackCooldown.isReady(now)) {
            return false;
        }
        attackCooldown.start(now);
        return true;
    }

    /**
     * Activa la habilidad especial (Strategy) si el cooldown venció. El
     * cooldown se consume al intentar, incluso si la estrategia se rechaza
     * (por ejemplo, un muro del Saboteador que desconecta el mapa).
     *
     * @param world el mundo
     * @return true si la habilidad se activó
     */
    public boolean useAbility(World world) {
        if (!isAlive() || !abilityCooldown.isReady(world.now())) {
            return false;
        }
        abilityCooldown.start(world.now());
        boolean ok = ability.activate(this, world);
        if (ok) {
            world.emitEvent(new AbilityUsed(id(), ability.type()));
        }
        return ok;
    }

    @Override
    public Rect bounds() {
        float s = GameConfig.HERO_SIZE;
        return new Rect(position().x() - s / 2f, position().y() - s / 2f, s, s);
    }

    @Override
    public void tickTimers(float dt) {
        super.tickTimers(dt);
        chargeSecondsLeft = Math.max(0f, chargeSecondsLeft - dt);
        if (dead) {
            respawnSecondsLeft = Math.max(0f, respawnSecondsLeft - dt);
        }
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
        // RF-12: el botín pesa — la velocidad base se divide por
        // (1 + 0.15 * cristales), fórmula de 01 §4.3 en GameConfig.
        float speed = GameConfig.effectiveSpeed(baseSpeed(), crystalCount())
                * speedMultiplier();
        Vec2 step = direction.normalized().times(speed * dt);
        setPosition(world.resolveMovement(position(), step));
        setVelocity(direction.normalized().times(speed));
    }
}
