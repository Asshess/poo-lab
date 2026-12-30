package ve.ucab.crystalheist.rules;

import java.util.LinkedHashMap;
import java.util.Map;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.event.CountdownCancelled;
import ve.ucab.crystalheist.event.CountdownStarted;
import ve.ucab.crystalheist.event.SuddenDeathStarted;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Victoria del modo Extracción (RF-21/22, acept. 3.7 del plan 03): el
 * primero en depositar {@link GameConfig#CRYSTALS_TO_WIN} cristales
 * dispara una cuenta regresiva final de
 * {@link GameConfig#FINAL_COUNTDOWN_SECONDS} segundos visible para todos
 * ({@link CountdownStarted}); los depositados quedan en la «bóveda» de su
 * Zona de Escape y un rival que entre a esa zona roba 1 cristal cada
 * {@link GameConfig#STEAL_SECONDS} segundos —si el total del líder baja de
 * 10, la cuenta se cancela ({@link CountdownCancelled})—; si la cuenta
 * llega a 0, gana ese jugador.
 *
 * <p>Con el límite global de la partida (las {@code MatchRules}: con el
 * mutador {@link Mutator#FRENESI} la partida dura 6 min) gana quien tenga más
 * depositados; el empate en la cabeza entra en muerte súbita de {@link
 * GameConfig#SUDDEN_DEATH_SECONDS} segundos (ambigüedad 3 de {@code 01} §3),
 * anunciada con {@link SuddenDeathStarted}: el primer depósito de la prórroga
 * gana; si nadie deposita, la partida termina sin ganador (empate).</p>
 *
 * <p>Es una clase con estado (no la interfaz {@code VictoryCondition} del
 * UML de {@code 02}): la cuenta, el robo y la prórroga son temporizadores
 * vivos, no una función pura {@code evaluate(MatchState)}; con un único
 * modo jugable en F3 la interfaz sería una abstracción especulativa
 * (decisión 28/12 de {@code docs/decisiones.md}). Lo tick-ea el
 * {@link World} en su paso final (después del depósito, para que los
 * cristales del tick ya cuenten) y el servidor consulta
 * {@link #isFinished()} / {@link #winnerId()} para emitir el
 * {@code MatchEnd} (RF-21: la victoria la decide el servidor, nunca el
 * cliente).</p>
 *
 * <p>Determinismo (regla de oro 4): todos los temporizadores son de
 * segundos acumulados con el {@code dt} inyectado del tick; los recorridos
 * de héroes son en orden de registro.</p>
 */
public final class ExtractionVictory {

    /** Sin líder: no hay cuenta regresiva activa (también «sin ganador»). */
    public static final int NO_LEADER = -1;

    /**
     * Estado de la cuenta: en muerte súbita el contador arranca en
     * {@link GameConfig#SUDDEN_DEATH_SECONDS}; {@code -1} indica que la
     * prórroga no está activa.
     */
    private static final float SIN_SUBITA = -1f;

    private int leaderId = NO_LEADER;
    private float countdownSecondsLeft;
    /** Segundos acumulados con un rival pisando la zona del líder. */
    private float stealTimer;
    private float suddenDeathSecondsLeft = SIN_SUBITA;
    /**
     * Depositados de cada héroe al arrancar la muerte súbita: un héroe que
     * supere su línea base es el primer que depositó en la prórroga (y
     * gana). {@code LinkedHashMap} en orden de registro: determinista.
     */
    private final Map<Integer, Integer> suddenDeathBaseline = new LinkedHashMap<>();
    private boolean finished;
    private int winnerId = NO_LEADER;

    /**
     * Avanza la victoria un tick. Lo llama {@link World#tick} después de
     * {@code updateDeposits} (los depósitos del tick ya cuentan) y solo
     * hace nada si la partida sigue viva.
     *
     * @param world el mundo (héroes, mapa y emisión de eventos)
     * @param dt    duración del tick en segundos
     */
    public void update(World world, float dt) {
        if (finished) {
            return;
        }
        if (leaderId != NO_LEADER) {
            updateCountdown(world, dt);
            return;
        }
        if (suddenDeathSecondsLeft != SIN_SUBITA) {
            updateSuddenDeath(world, dt);
            return;
        }
        Hero trigger = firstHeroWithDepositsAtLeast(world, GameConfig.CRYSTALS_TO_WIN);
        if (trigger != null) {
            startCountdown(world, trigger);
            return;
        }
        if (world.now() >= world.rules().matchSeconds()) {
            checkTimeLimit(world);
        }
    }

    /**
     * Cuenta regresiva activa: el robo en la zona del líder y el descuento
     * de la cuenta. Un robo solo cancela la cuenta si el total del líder
     * baja de {@link GameConfig#CRYSTALS_TO_WIN}; al llegar la cuenta a 0
     * gana el líder.
     */
    private void updateCountdown(World world, float dt) {
        Hero leader = findHero(world, leaderId);
        if (leader == null) {
            // El líder se retiró de la partida (dormido que cumplió su
            // plazo): la cuenta muere con él, sin evento (nadie robó).
            leaderId = NO_LEADER;
            countdownSecondsLeft = 0f;
            stealTimer = 0f;
            return;
        }
        Hero thief = rivalInLeaderZone(world, leader);
        if (thief == null) {
            stealTimer = 0f;
        } else {
            stealTimer += dt;
            if (stealTimer >= GameConfig.STEAL_SECONDS) {
                stealTimer = 0f;
                leader.addDeposited(-1);
                if (leader.depositedCount() < GameConfig.CRYSTALS_TO_WIN) {
                    world.emitEvent(new CountdownCancelled(thief.id()));
                    leaderId = NO_LEADER;
                    countdownSecondsLeft = 0f;
                    return;
                }
            }
        }
        countdownSecondsLeft -= dt;
        if (countdownSecondsLeft <= 0f) {
            finished = true;
            winnerId = leaderId;
        }
    }

    /**
     * Muerte súbita (ambig. 3 de {@code 01} §3): el primer héroe que
     * supere su línea base de depositados gana; vencida la prórroga sin
     * depósitos, la partida termina sin ganador.
     */
    private void updateSuddenDeath(World world, float dt) {
        for (Hero hero : world.heroes()) {
            Integer baseline = suddenDeathBaseline.get(hero.id());
            if (baseline != null && hero.depositedCount() > baseline) {
                finished = true;
                winnerId = hero.id();
                return;
            }
        }
        suddenDeathSecondsLeft -= dt;
        if (suddenDeathSecondsLeft <= 0f) {
            finished = true;
            winnerId = NO_LEADER; // empate persistente: sin ganador
        }
    }

    /**
     * Límite global alcanzado sin cuenta activa: gana el de más
     * depositados; empate en la cabeza → muerte súbita. Sin héroes en la
     * partida (todos se fueron) termina sin ganador.
     */
    private void checkTimeLimit(World world) {
        Hero top = null;
        boolean tie = false;
        for (Hero hero : world.heroes()) {
            if (top == null || hero.depositedCount() > top.depositedCount()) {
                top = hero;
                tie = false;
            } else if (hero.depositedCount() == top.depositedCount()) {
                tie = true;
            }
        }
        if (top == null) {
            finished = true;
            winnerId = NO_LEADER;
            return;
        }
        if (tie) {
            suddenDeathSecondsLeft = GameConfig.SUDDEN_DEATH_SECONDS;
            suddenDeathBaseline.clear();
            for (Hero hero : world.heroes()) {
                suddenDeathBaseline.put(hero.id(), hero.depositedCount());
            }
            // F3 fase 6: el aviso viaja a todos los clientes (banner con
            // reloj local, solo display); la prórroga la lleva el servidor.
            world.emitEvent(new SuddenDeathStarted());
        } else {
            finished = true;
            winnerId = top.id();
        }
    }

    /** Arranca la cuenta final para el líder y avisa a todos. */
    private void startCountdown(World world, Hero leader) {
        leaderId = leader.id();
        countdownSecondsLeft = GameConfig.FINAL_COUNTDOWN_SECONDS;
        stealTimer = 0f;
        world.emitEvent(new CountdownStarted(leaderId));
    }

    /**
     * @return el primer héroe (en orden de registro) con al menos
     *         {@code minDeposited} cristales depositados, o {@code null}
     */
    private Hero firstHeroWithDepositsAtLeast(World world, int minDeposited) {
        for (Hero hero : world.heroes()) {
            if (hero.depositedCount() >= minDeposited) {
                return hero;
            }
        }
        return null;
    }

    /**
     * @return el primer rival vivo (en orden de registro) pisando la Zona
     *         de Escape del líder —la casilla del centro del héroe, mismo
     *         criterio que el depósito—, o {@code null} si nadie está
     */
    private Hero rivalInLeaderZone(World world, Hero leader) {
        Integer leaderIndex = world.playerIndexOf(leader.id());
        if (leaderIndex == null) {
            return null;
        }
        for (Hero hero : world.heroes()) {
            if (hero.id() == leader.id() || !hero.isAlive()) {
                continue;
            }
            if (inZone(world, hero, leaderIndex)) {
                return hero;
            }
        }
        return null;
    }

    /** @return true si el centro del héroe cae en la Zona de Escape dada. */
    private boolean inZone(World world, Hero hero, int playerIndex) {
        int col = (int) Math.floor(hero.position().x());
        int row = (int) Math.floor(hero.position().y());
        for (Vec2 cell : world.map().zoneCells(playerIndex)) {
            if ((int) cell.x() == col && (int) cell.y() == row) {
                return true;
            }
        }
        return false;
    }

    /** @return el héroe con ese id, o {@code null} si se retiró. */
    private Hero findHero(World world, int heroId) {
        for (Hero hero : world.heroes()) {
            if (hero.id() == heroId) {
                return hero;
            }
        }
        return null;
    }

    /** @return true si la partida terminó (hay ganador o empate firme). */
    public boolean isFinished() {
        return finished;
    }

    /**
     * @return el id del ganador, o {@link #NO_LEADER} (-1) si aún no hay
     *         decisión o el final es un empate sin ganador
     */
    public int winnerId() {
        return winnerId;
    }

    /** @return true si hay una cuenta regresiva final activa. */
    public boolean isCountdownActive() {
        return leaderId != NO_LEADER;
    }

    /** @return el héroe líder de la cuenta, o {@link #NO_LEADER}. */
    public int leaderId() {
        return leaderId;
    }

    /** @return segundos de la cuenta final restantes (0 si no hay cuenta). */
    public float countdownSecondsLeft() {
        return countdownSecondsLeft;
    }

    /** @return true si la muerte súbita está activa. */
    public boolean isInSuddenDeath() {
        return suddenDeathSecondsLeft != SIN_SUBITA;
    }

    /** @return segundos de muerte súbita restantes ({@code -1} si no aplica). */
    public float suddenDeathSecondsLeft() {
        return suddenDeathSecondsLeft;
    }
}