package ve.ucab.crystalheist.hero;

import java.util.List;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.ability.Cooldown;
import ve.ucab.crystalheist.ability.SpecialAbility;
import ve.ucab.crystalheist.event.AbilityUsed;
import ve.ucab.crystalheist.event.DashUsed;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.item.Inventory;
import ve.ucab.crystalheist.model.Character;
import ve.ucab.crystalheist.model.Rect;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;
import ve.ucab.crystalheist.rules.MatchRules;
import ve.ucab.crystalheist.rules.Mutator;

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
    /**
     * Reglas de balance de la partida (F4 fase 5, doc 16 §M3): de aquí el
     * héroe aplica los multiplicadores del mutador (cadencia y cooldowns,
     * brillo, peso y velocidad). Se inyecta por constructor; con {@link
     * Mutator#NONE} valen 1 y el héroe queda idéntico al de {@link GameConfig}.
     */
    private final MatchRules rules;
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
     * Bajas contra rivales (F3 fase 5): las acredita el {@link World} al
     * morir un héroe cuyo último atacante identificado ({@code
     * lastAttackerId}) es este. Viaja en las stats del {@code MatchEnd}
     * (RF-21).
     */
    private int killCount;
    /**
     * Muertes del héroe (F4 fase 5, S10): las cuenta el {@link World} en
     * {@code die}, antes del respawn. Viaja en las stats del {@code
     * MatchEnd}.
     */
    private int deaths;
    /**
     * Bloques destructibles rotos por el héroe (F4 fase 5, S10): los
     * acredita el {@link World} cuando un proyectil suyo o la embestida del
     * Tanque rompen un bloque.
     */
    private int blocksBroken;
    /**
     * Daño total infligido a otros jugadores (F4 fase 5, S10): lo acredita
     * el {@link World} cuando un proyectil o una trampa suya daña a un
     * rival. El daño de guardias no cuenta.
     */
    private int damageDealt;
    /**
     * Camuflaje activo (RF-20): un héroe camuflado no lo detectan los
     * guardias (05 §3) y su brillo vale cero. Lo pone y lo quita el bonus
     * CAMOUFLAGE vía {@code Camuflaje.apply/expire} (F3 fase 4); el reloj
     * de los 5 s lo lleva el {@link World}, no el héroe.
     */
    private boolean camouflaged;
    /**
     * Propulsor activo (RF-19): coeficiente de peso 0,075 y +25 % de
     * velocidad. Lo pone y lo quita {@code SpeedBooster.apply/expire}; el
     * reloj de los 6 s lo lleva el {@link World}.
     */
    private boolean boosterActive;
    /**
     * Ventana «cooldown a cero» del Supercargador abierta (RF-19): usar la
     * habilidad no consume cooldown. La abre y la cierra
     * {@code Supercharger.apply/expire}; el reloj de los 5 s lo lleva el
     * {@link World}.
     */
    private boolean supercharged;
    /**
     * Unidades de peso máximas cargadas a la vez (F4 M8, doc 16 §M8): la
     * actualiza {@link #pickUp} tras cada recogida (depurar y morir solo
     * bajan el peso, así que el máximo solo puede subir al recoger). Es la
     * estadística de «El Codicioso»; viaja a las stats del cierre de
     * partida.
     */
    private int maxWeightUnits;
    /**
     * Segundos con Camuflaje activo acumulados (F4 M8, doc 16 §M8): los
     * suma el {@link World} en {@code updateActiveBonuses} mientras el
     * bonus activo es CAMOUFLAGE. Es la estadística de «El Fantasma»
     * (desempate: menos guardias atraídos).
     */
    private float camouflageSeconds;
    /**
     * Veces que un guardia pasó a Persecución contra este héroe (F4 M8, doc
     * 16 §M8): las acredita {@code Guard.startChase} al emitir
     * {@link ve.ucab.crystalheist.event.GuardAlerted}. Es la estadística de
     * «El Cebo» (más es mejor) y el desempate de «El Fantasma» (menos es
     * mejor).
     */
    private int guardsAttracted;
    /**
     * Daño con trampas acreditado al dueño (F4 M8, doc 16 §M8): lo suma el
     * {@link World} en {@code explodeTrap} al dueño de cada trampa que
     * golpea a un rival (el daño nominal que alcanzó, mismo criterio que
     * {@code damageDealt}). Es la estadística de «El Artificiero»; los
     * barriles (M6, fase 9) acreditarán el mismo contador.
     */
    private int trapDamage;
    /**
     * Enfriamiento del salto corto (F4 M9, doc 16 §M9): {@value
     * GameConfig#DASH_COOLDOWN_SECONDS} s multiplicados por el
     * {@code cooldownMul()} del mutador (TURBO lo acorta, igual que el
     * disparo y la habilidad). El {@link World} lo consulta en
     * {@link #tryDash}.
     */
    private final Cooldown dashCooldown;
    /** Segundos de salto restantes (> 0 mientras el dash dura). */
    private float dashSecondsLeft;
    /** Distancia total del dash en curso (casillas; ya escalada por peso). */
    private float dashDistance;
    /** Dirección del dash en curso (la mirada al inicio; no gira a mitad). */
    private Vec2 dashDirection = Vec2.ZERO;

    /**
     * Crea el héroe con las reglas estándar (sin mutador: {@link Mutator#NONE},
     * todos los factores valen 1).
     */
    protected Hero(int id, String name, HeroClass heroClass, Vec2 position,
            SpecialAbility ability) {
        this(id, name, heroClass, position, ability, MatchRules.of(Mutator.NONE));
    }

    /**
     * @param rules reglas de balance de la partida (Strategy, doc 16 §M3): de
     *              aquí se multiplican la cadencia, los cooldowns, el brillo,
     *              el peso y la velocidad del mutador elegido. Lo pasan {@link
     *              HeroFactory} y la sala; con {@link Mutator#NONE} todo vale 1.
     */
    protected Hero(int id, String name, HeroClass heroClass, Vec2 position,
            SpecialAbility ability, MatchRules rules) {
        super(id, position, heroClass.maxHp(), heroClass.baseSpeed());
        this.heroClass = heroClass;
        this.name = name;
        this.ability = ability;
        this.rules = rules;
        // El mutador TURBO acorta la cadencia y los cooldowns (cooldownMul
        // < 1); con NONE vale 1 y quedan idénticos a GameConfig.
        this.attackCooldown =
                new Cooldown((1f / heroClass.fireRate()) * rules.cooldownMul());
        this.abilityCooldown =
                new Cooldown(heroClass.abilityCooldownSeconds() * rules.cooldownMul());
        // M9 (doc 16 §M9): el dash también se acorta con el cooldownMul del
        // mutador (TURBO acorta «cadencia y cooldowns»); con NONE son 4 s.
        this.dashCooldown =
                new Cooldown(GameConfig.DASH_COOLDOWN_SECONDS * rules.cooldownMul());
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
        // M8 (doc 16 §M8): el peso máximo cargado a la vez solo puede subir
        // al recoger (depurar y morir bajan el peso), así que basta con
        // actualizarlo aquí — «El Codicioso» gana el que más cargó.
        maxWeightUnits = Math.max(maxWeightUnits, weightUnits());
    }

    /** @return cristales en el inventario. */
    public int crystalCount() {
        return inventory.count();
    }

    /**
     * Unidades de peso portadas (F4 M5, doc 16 §M5): suma de los kinds de
     * los cristales del inventario (normal = 1, mayor = 3). Las fórmulas de
     * {@code 01} §4.3 (velocidad, brillo, detección) las consumen en lugar
     * del número de cristales. Con el flag {@code bigCrystal} apagado todos
     * los cristales son normales, así que esto coincide con
     * {@link #crystalCount()} y el juego queda idéntico al PDF (regla dura
     * de F4). El plan lo pedía como {@code Inventory.weightUnits()};
     * {@code Inventory<T>} es genérico y solo cristales tienen valor, así
     * que vive aquí (anotado en {@code docs/decisiones.md}).
     *
     * @return unidades de peso del inventario (≥ 0)
     */
    public int weightUnits() {
        int units = 0;
        for (Crystal crystal : inventory.items()) {
            units += crystal.kind();
        }
        return units;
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
     * resolver un depósito en la Zona de Escape). Con un {@code count}
     * negativo resta: lo usa el robo en la bóveda de la cuenta final (F3
     * fase 5, RF-22) cuando un rival baja el total del líder.
     *
     * @param count cuántos cristales se depositaron (o se restan al robar)
     */
    public void addDeposited(int count) {
        this.depositedCount += count;
    }

    /** @return bajas contra rivales acreditadas (stats del {@code MatchEnd}). */
    public int killCount() {
        return killCount;
    }

    /** Suma una baja (lo llama el {@link World} al acreditar la muerte de un rival). */
    public void addKill() {
        this.killCount++;
    }

    /** @return muertes del héroe (stats del {@code MatchEnd}, S10). */
    public int deathCount() {
        return deaths;
    }

    /** Suma una muerte (lo llama el {@link World} en {@code die}). */
    public void addDeath() {
        this.deaths++;
    }

    /** @return bloques destructibles rotos por el héroe (S10). */
    public int blocksBrokenCount() {
        return blocksBroken;
    }

    /** Suma un bloque roto (lo llama el {@link World} al romperlo con autor identificado). */
    public void addBlockBroken() {
        this.blocksBroken++;
    }

    /** @return daño total infligido a otros jugadores (S10). */
    public int damageDealtCount() {
        return damageDealt;
    }

    /**
     * Suma daño infligido a un rival (lo llama el {@link World} cuando un
     * proyectil o una trampa del héroe daña a otro héroe).
     *
     * @param amount puntos de daño aplicados
     */
    public void addDamageDealt(int amount) {
        this.damageDealt += amount;
    }

    /** @return unidades de peso máximas cargadas a la vez (M8, «El Codicioso»). */
    public int maxWeightUnits() {
        return maxWeightUnits;
    }

    /** @return segundos con Camuflaje activo acumulados (M8, «El Fantasma»). */
    public float camouflageSeconds() {
        return camouflageSeconds;
    }

    /**
     * Suma segundos de camuflaje (lo llama el {@link World} en
     * {@code updateActiveBonuses} mientras el bonus activo es CAMOUFLAGE;
     * F4 M8, doc 16 §M8).
     *
     * @param seconds delta del tick en segundos
     */
    public void addCamoSeconds(float seconds) {
        this.camouflageSeconds += seconds;
    }

    /** @return guardias que pasaron a Persecución contra el héroe (M8, «El Cebo»). */
    public int guardsAttractedCount() {
        return guardsAttracted;
    }

    /**
     * Suma un guardia atraído (lo llama {@code Guard.startChase} al pasar a
     * Persecución contra este héroe; F4 M8, doc 16 §M8). También es el
     * desempate de «El Fantasma» (ahí menos es mejor).
     */
    public void addGuardAttracted() {
        this.guardsAttracted++;
    }

    /** @return daño con trampas acreditado al héroe como dueño (M8). */
    public int trapDamageCount() {
        return trapDamage;
    }

    /**
     * Suma daño de trampa acreditado (lo llama el {@link World} en
     * {@code explodeTrap} al dueño de la trampa cuando golpea a un rival;
     * F4 M8, doc 16 §M8). Los barriles (M6) usarán el mismo contador.
     *
     * @param amount daño nominal del golpe que alcanzó
     */
    public void addTrapDamage(int amount) {
        this.trapDamage += amount;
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
        // M9: el dash en curso se cancela al morir — si no, el respawn
        // heredaría el movimiento pendiente y el héroe saldría volando.
        this.dashSecondsLeft = 0f;
        this.dashDirection = Vec2.ZERO;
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
     * Radio de brillo del héroe (RF-13): {@code 1.5 + 0.35 * n} casillas,
     * multiplicado por el brillo del mutador ({@link Mutator#APAGON} lo baja
     * al 60 %); crece con el botín y lo delata. Los guardias lo usarán para
     * detectar (fase 3) y el cliente lo dibuja como halo. Con camuflaje activo
     * (RF-20) vale cero: el héroe queda oculto.
     *
     * <p>{@code n} son <b>unidades de peso</b> ({@link #weightUnits()}, F4
     * M5): el cristal mayor brilla como tres. Con el flag {@code bigCrystal}
     * apagado coincide con el número de cristales (PDF exacto).</p>
     */
    public float glowRadius() {
        return camouflaged ? 0f : GameConfig.glowRadius(weightUnits()) * rules.glowMul();
    }

    /**
     * Radio de detección de los guardias (RF-13, {@code 01} §4.3):
     * {@code 4.0 + 0.5 * n} casillas, con {@code n} en unidades de peso
     * ({@link #weightUnits()}, F4 M5: el cristal mayor se detecta como
     * tres). Con camuflaje activo (RF-20) vale cero: el héroe no delata su
     * brillo.
     */
    public float detectRadius() {
        return camouflaged ? 0f : GameConfig.detectRadius(weightUnits());
    }

    /** @return true si el héroe está camuflado (RF-20; lo activa el bonus de la fase 4). */
    public boolean isCamouflaged() {
        return camouflaged;
    }

    /**
     * Activa o desactiva el camuflaje (RF-20). Lo llaman {@code
     * Camuflaje.apply/expire} a través del {@link World} (que lleva el reloj
     * de los 5 s); los guardias no detectan héroes camuflados (05 §3).
     *
     * @param camouflaged true para camuflarse
     */
    public void setCamouflaged(boolean camouflaged) {
        this.camouflaged = camouflaged;
    }

    /**
     * Activa o desactiva el Propulsor (RF-19). Lo llaman {@code
     * SpeedBooster.apply/expire} a través del {@link World} (que lleva el
     * reloj de los 6 s): activo, el coeficiente de peso baja a {@link
     * GameConfig#BOOSTER_WEIGHT_COEFFICIENT} y la velocidad suma {@link
     * GameConfig#BOOSTER_SPEED_MULT}.
     *
     * @param active true para activar el propulsor
     */
    public void setBoosterActive(boolean active) {
        this.boosterActive = active;
    }

    /** @return true si el Propulsor está activo (RF-19). */
    public boolean isBoosterActive() {
        return boosterActive;
    }

    /**
     * Abre o cierra la ventana «cooldown a cero» del Supercargador (RF-19).
     * La abren {@code Supercharger.apply} (además deja la habilidad lista de
     * inmediato) y la cierra {@code Supercharger.expire}, a través del
     * {@link World} (que lleva el reloj de los 5 s).
     *
     * @param active true para abrir la ventana
     */
    public void setSupercharged(boolean active) {
        this.supercharged = active;
    }

    /** @return true si la ventana «cooldown a cero» está abierta (RF-19). */
    public boolean isSupercharged() {
        return supercharged;
    }

    /**
     * Coeficiente de peso vigente: {@link GameConfig#WEIGHT_COEFFICIENT}
     * (0,15) o {@link GameConfig#BOOSTER_WEIGHT_COEFFICIENT} (0,075) con
     * Propulsor activo (01 §4.3), multiplicado por el peso del mutador
     * ({@link Mutator#PLOMO} lo sube un 50 %).
     */
    public float weightCoefficient() {
        float base = isBoosterActive() ? GameConfig.BOOSTER_WEIGHT_COEFFICIENT
                : GameConfig.WEIGHT_COEFFICIENT;
        return base * rules.weightMul();
    }

    /**
     * Multiplicador de velocidad por embestida activa (1 sin embestida;
     * {@link GameConfig#CHARGE_SPEED_MULT} durante la del Tanque) y por
     * Propulsor ({@link GameConfig#BOOSTER_SPEED_MULT}); ambos se multiplican.
     */
    public float speedMultiplier() {
        float mult = isCharging() ? GameConfig.CHARGE_SPEED_MULT : 1f;
        return isBoosterActive() ? mult * GameConfig.BOOSTER_SPEED_MULT : mult;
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
        // Supercargador (RF-19): dentro de su ventana la habilidad no consume
        // cooldown — el «cooldown a cero 5 s» de 01 §4.4 permite encadenar
        // activaciones durante la ventana.
        if (!isSupercharged()) {
            abilityCooldown.start(world.now());
        }
        boolean ok = ability.activate(this, world);
        if (ok) {
            world.emitEvent(new AbilityUsed(id(), ability.type()));
        }
        return ok;
    }

    /**
     * Salto corto (F4 M9, doc 16 §M9): arranca el dash en la dirección de
     * movimiento actual (o la mirada si está quieto) si el cooldown venció.
     * El cooldown se consume al ejecutar; el {@link World} valida antes el
     * interruptor {@code dash} y la clase (el Tanque no lo tiene).
     *
     * <p>«Más corto cuanto más peso lleves»: la distancia es {@link
     * GameConfig#DASH_DISTANCE_TILES} multiplicada por el factor de
     * velocidad con peso ({@code 1 / (1 + coef * n)}); el coeficiente es el
     * vigente ({@link #weightCoefficient()}, con Propulsor baja a 0,075 y
     * con PLOMO sube). <b>Sin invulnerabilidad</b> (doc 16 §M9): el dash no
     * toca el estado de invulnerabilidad.</p>
     *
     * @param world el mundo (reloj y emisión del evento)
     * @return true si el dash se ejecutó
     */
    public boolean tryDash(World world) {
        if (!isAlive() || !dashCooldown.isReady(world.now())) {
            return false;
        }
        dashCooldown.start(world.now());
        float factor = GameConfig.effectiveSpeed(1f, weightUnits(), weightCoefficient());
        dashDistance = GameConfig.DASH_DISTANCE_TILES * factor;
        dashSecondsLeft = GameConfig.DASH_DURATION_SECONDS;
        Vec2 direction = moveIntent();
        dashDirection = direction.length() > 0f ? direction.normalized() : facing();
        world.emitEvent(new DashUsed(id()));
        return true;
    }

    /** @return true si el salto corto está en curso (M9). */
    public boolean isDashing() {
        return dashSecondsLeft > 0f;
    }

    /**
     * Segundos restantes del dash en curso (0 si no hay dash). Los usan los
     * tests para verificar la duración exacta; es solo display (la posición
     * la manda el snapshot).
     */
    public float dashSecondsLeft() {
        return dashSecondsLeft;
    }

    /**
     * @return área cuadrada de {@link GameConfig#HERO_SIZE} centrada en la
     *         posición (colisiones, picks de bonus y disparos)
     */
    @Override
    public Rect bounds() {
        float s = GameConfig.HERO_SIZE;
        return new Rect(position().x() - s / 2f, position().y() - s / 2f, s, s);
    }

    /**
     * Avanza además la carga de la habilidad y, si está muerto, la cuenta de
     * reaparición. Los efectos de bonus no llevan reloj aquí: el {@code World}
     * caduca el bonus activo y llama a {@code expire}.
     *
     * @param dt duración del tick en segundos
     */
    @Override
    public void tickTimers(float dt) {
        super.tickTimers(dt);
        chargeSecondsLeft = Math.max(0f, chargeSecondsLeft - dt);
        // Los efectos de bonus (camuflaje, propulsor, supercargador) no llevan
        // reloj aquí: el World caduca el bonus activo y llama a expire()
        // (F3 fase 4). El héroe solo guarda el estado resultante.
        if (dead) {
            respawnSecondsLeft = Math.max(0f, respawnSecondsLeft - dt);
        }
    }

    /**
     * Paso de simulación del héroe: con dash en curso se desliza en la
     * dirección fijada al inicio (el salto no gira a mitad, M9); si no, aplica
     * la intención de movimiento con colisión por eje. Un héroe muerto no se
     * actualiza (el {@code World} gestiona la reaparición).
     *
     * @param dt duración del tick en segundos
     * @param world mundo de la partida (colisiones y resolución de movimiento)
     */
    @Override
    public void update(float dt, World world) {
        if (!isAlive()) {
            return;
        }
        // M9 (doc 16 §M9): el dash es un movimiento comprometido — la
        // dirección se fijó al inicio (tryDash) y el héroe se desliza a la
        // velocidad del salto hasta agotar los 0,15 s, con colisión por eje
        // (resolveMovement). Durante el dash la intención del jugador no se
        // aplica: el salto no gira a mitad. El último tick recorre solo la
        // fracción restante (min(dt, restante)): así la distancia total es
        // exactamente dashDistance aunque el tick no caiga en la frontera.
        if (dashSecondsLeft > 0f) {
            float stepTime = Math.min(dt, dashSecondsLeft);
            float speed = dashDistance / GameConfig.DASH_DURATION_SECONDS;
            dashSecondsLeft -= stepTime;
            Vec2 step = dashDirection.times(speed * stepTime);
            setPosition(world.resolveMovement(position(), step));
            setVelocity(dashDirection.times(speed));
            return;
        }
        Vec2 direction = moveIntent();
        if (direction == Vec2.ZERO || direction.length() == 0f) {
            setVelocity(Vec2.ZERO);
            return;
        }
        // RF-12: el botín pesa — la velocidad base se divide por
        // (1 + coef * n), fórmula de 01 §4.3 en GameConfig; con Propulsor
        // activo el coeficiente baja a 0,075 y el +25 % lo aporta
        // speedMultiplier(). El mutador TURBO suma su speedMul() final.
        // n = unidades de peso (F4 M5, weightUnits()): el cristal mayor
        // pesa como tres; con bigCrystal apagado es el número de cristales.
        float speed = GameConfig.effectiveSpeed(baseSpeed(), weightUnits(),
                weightCoefficient()) * speedMultiplier() * rules.speedMul();
        Vec2 step = direction.normalized().times(speed * dt);
        setPosition(world.resolveMovement(position(), step));
        setVelocity(direction.normalized().times(speed));
    }
}
