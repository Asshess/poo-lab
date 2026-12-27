package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.event.CountdownCancelled;
import ve.ucab.crystalheist.event.CountdownStarted;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.SuddenDeathStarted;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.ExtractionVictory;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests de la victoria de Extracción (RF-21/22, acept. 3.7 del plan 03, F3
 * fase 5) sobre el mapa real {@code vault01}: la secuencia completa
 * 10 depositados → cuenta final → robo en la bóveda → cancela o gana, el
 * límite global de 8 min (gana el de más depositados), el empate en la
 * cabeza → muerte súbita de 30 s (primer depósito gana / sin depósitos
 * empate) y los eventos {@link CountdownStarted}/{@link CountdownCancelled}.
 * Cada test de regla lleva su caso que la viola y el que la cumple.
 */
class ExtractionVictoryTest {

    private static final float DT = 1f / 30f;

    private World world;
    private Hero leader;
    private Hero thief;
    private Hero rival;

    @BeforeEach
    void prepararMundo() throws Exception {
        world = new World(MapLoader.loadVault01(), new Random(7));
        leader = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, world.map().spawnCenter(1));
        thief = HeroFactory.create(2, "Beto", HeroClass.TANK, world.map().spawnCenter(2));
        rival = HeroFactory.create(3, "Cara", HeroClass.SABOTEUR, world.map().spawnCenter(3));
        world.addHero(leader, 1);
        world.addHero(thief, 2);
        world.addHero(rival, 3);
        world.drainEvents();
    }

    /** Pone al ladrón (rival vivo) a pisar la Zona de Escape del líder. */
    private void ladronEnZonaDelLider() {
        Vec2 cell = world.map().zoneCells(1).get(0);
        thief.setPosition(new Vec2(cell.x() + 0.5f, cell.y() + 0.5f));
    }

    // RF-22: el primero en depositar 10 dispara la cuenta final (caso que la
    // viola: con 9 depositados no hay cuenta; el que la cumple: con 10 sí).

    @Test
    void nueveDepositadosNoArrancanLaCuentaFinal() {
        leader.addDeposited(GameConfig.CRYSTALS_TO_WIN - 1);
        world.tick(DT);
        assertFalse(world.victory().isCountdownActive(),
                "con 9 depositados la cuenta final no debe arrancar");
        assertFalse(world.victory().isFinished());
    }

    @Test
    void diezDepositosArrancanLaCuentaRegresivaFinal() {
        leader.addDeposited(GameConfig.CRYSTALS_TO_WIN);
        world.drainEvents();
        world.tick(DT);
        assertTrue(world.victory().isCountdownActive(),
                "10 depositados deben activar la cuenta regresiva final");
        assertEquals(leader.id(), world.victory().leaderId());
        List<GameEvent> eventos = world.drainEvents();
        assertTrue(eventos.stream()
                        .anyMatch(e -> e instanceof CountdownStarted cs && cs.leaderId() == leader.id()),
                "debe emitirse CountdownStarted(líder)");
    }

    // RF-22: la cuenta llega a 0 y gana el líder si nadie le roba (caso que
    // la viola: un rival en la zona cancela; el que la cumple: sin rival, gana).

    @Test
    void laCuentaRegresivaLlegaACeroYGanaElLider() {
        leader.addDeposited(GameConfig.CRYSTALS_TO_WIN);
        world.tick(DT); // arranca la cuenta (sin rivales en la zona)
        int ticks = 0;
        while (!world.victory().isFinished() && ticks < 400) {
            world.tick(DT);
            ticks++;
        }
        assertTrue(world.victory().isFinished(), "la cuenta de 10 s debe llegar a 0");
        assertEquals(leader.id(), world.victory().winnerId(), "gana el líder que conservó la bóveda");
    }

    // RF-22: un rival en la zona roba y, si el total baja de 10, la cuenta se
    // cancela (caso que la viola: robar sin bajar de 10 no cancela; el que la
    // cumple: bajar de 10 cancela).

    @Test
    void unRivalEnLaZonaDelLiderRobaYCancelaLaCuenta() {
        leader.addDeposited(GameConfig.CRYSTALS_TO_WIN);
        world.tick(DT); // arranca la cuenta
        ladronEnZonaDelLider();
        world.drainEvents();
        int ticks = 0;
        // 2 s de robo (60 ticks) + margen: el total debe bajar de 10 y cancelar.
        while (leader.depositedCount() >= GameConfig.CRYSTALS_TO_WIN && ticks < 80) {
            world.tick(DT);
            ticks++;
        }
        assertEquals(GameConfig.CRYSTALS_TO_WIN - 1, leader.depositedCount(),
                "el rival debe robar 1 cristal de la bóveda a los 2 s");
        assertFalse(world.victory().isCountdownActive(),
                "el total bajó de 10: la cuenta debe cancelarse");
        assertFalse(world.victory().isFinished());
        assertTrue(world.drainEvents().stream()
                        .anyMatch(e -> e instanceof CountdownCancelled cc && cc.stealerId() == thief.id()),
                "debe emitirse CountdownCancelled(ladrón)");
    }

    @Test
    void robarSinBajarElTotalDeDiezNoCancelaLaCuenta() {
        leader.addDeposited(GameConfig.CRYSTALS_TO_WIN + 2); // 12: holgura de 2
        world.tick(DT);
        ladronEnZonaDelLider();
        world.drainEvents();
        for (int i = 0; i < 70; i++) {
            world.tick(DT);
        }
        assertEquals(GameConfig.CRYSTALS_TO_WIN + 1, leader.depositedCount(),
                "el rival robó 1 cristal (12 → 11)");
        assertTrue(world.victory().isCountdownActive(),
                "11 >= 10: la cuenta NO se cancela");
        assertFalse(world.victory().isFinished());
        assertTrue(world.drainEvents().stream().noneMatch(e -> e instanceof CountdownCancelled),
                "no debe emitirse CountdownCancelled mientras el total no baje de 10");
    }

    @Test
    void unRivalFueraDeLaZonaNoRoba() {
        leader.addDeposited(GameConfig.CRYSTALS_TO_WIN);
        world.tick(DT);
        // thief y rival se quedan en su spawn (fuera de la zona 1).
        for (int i = 0; i < 70; i++) {
            world.tick(DT);
        }
        assertEquals(GameConfig.CRYSTALS_TO_WIN, leader.depositedCount(),
                "sin rival en la zona no hay robo");
        assertTrue(world.drainEvents().stream().noneMatch(e -> e instanceof CountdownCancelled));
    }

    // Límite global (8 min): gana el de más depositados (caso que la viola:
    // el empate no decide por depositados; el que la cumple: más depositados gana).

    @Test
    void elLimiteGlobalDeTiempoGanaElDeMasDepositados() {
        leader.addDeposited(5);
        thief.addDeposited(3);
        // rival (Cara) se queda en 0.
        int ticks = 0;
        while (!world.victory().isFinished() && ticks < 20_000) {
            world.tick(DT);
            ticks++;
        }
        assertTrue(world.victory().isFinished(), "a los 8 min la partida debe terminar");
        assertEquals(leader.id(), world.victory().winnerId(),
                "5 depositados ganen a 3 y a 0");
    }

    // Ambigüedad 3 de 01 §3: empate en la cabeza → muerte súbita de 30 s;
    // el primer depósito de la prórroga gana (caso que la viola: sin súbita
    // el empate no tendría desenlace; el que la cumple: primer depósito gana).

    @Test
    void elEmpateEnElLimiteEntraEnMuerteSubitaYElPrimerDepositoGana() {
        leader.addDeposited(5);
        thief.addDeposited(5);
        int ticks = 0;
        while (!world.victory().isInSuddenDeath() && ticks < 20_000) {
            world.tick(DT);
            ticks++;
        }
        assertTrue(world.victory().isInSuddenDeath(), "empate en la cabeza: muerte súbita");
        assertFalse(world.victory().isFinished(), "la prórroga aún no termina");
        // El ladrón deposita uno más (5 → 6, supera su línea base): gana.
        thief.addDeposited(1);
        world.tick(DT);
        assertTrue(world.victory().isFinished());
        assertEquals(thief.id(), world.victory().winnerId(),
                "el primer que deposita en la muerte súbita gana");
    }

    @Test
    void laMuerteSubitaSinDepositosTerminaSinGanador() {
        leader.addDeposited(5);
        thief.addDeposited(5);
        int ticks = 0;
        while (!world.victory().isInSuddenDeath() && ticks < 20_000) {
            world.tick(DT);
            ticks++;
        }
        assertTrue(world.victory().isInSuddenDeath());
        ticks = 0;
        while (!world.victory().isFinished() && ticks < 2_000) {
            world.tick(DT);
            ticks++;
        }
        assertTrue(world.victory().isFinished(), "vencida la prórroga de 30 s termina");
        assertEquals(ExtractionVictory.NO_LEADER, world.victory().winnerId(),
                "empate persistente: sin ganador");
    }

    // F3 fase 6 (ambig. 3 de 01 §3): la muerte súbita se anuncia con un
    // evento para que todos los clientes muestren el banner (caso que la
    // viola: sin evento el banner nunca aparece; el que la cumple: el
    // empate en el límite emite SuddenDeathStarted, y un límite con líder
    // claro no lo emite).

    @Test
    void elEmpateEnElLimiteEmiteSuddenDeathStarted() {
        leader.addDeposited(5);
        thief.addDeposited(5);
        world.drainEvents();
        int ticks = 0;
        while (!world.victory().isInSuddenDeath() && ticks < 20_000) {
            world.tick(DT);
            ticks++;
        }
        assertTrue(world.victory().isInSuddenDeath(), "empate en la cabeza: muerte súbita");
        List<GameEvent> eventos = world.drainEvents();
        assertTrue(eventos.stream().anyMatch(e -> e instanceof SuddenDeathStarted),
                "el límite en empate debe emitir SuddenDeathStarted (banner del cliente)");
    }

    @Test
    void elLimiteConLiderClaroNoEmiteSuddenDeathStarted() {
        leader.addDeposited(5);
        thief.addDeposited(3);
        world.drainEvents();
        int ticks = 0;
        while (!world.victory().isFinished() && ticks < 20_000) {
            world.tick(DT);
            ticks++;
        }
        assertTrue(world.victory().isFinished());
        assertFalse(world.drainEvents().stream().anyMatch(e -> e instanceof SuddenDeathStarted),
                "sin empate no hay muerte súbita que anunciar");
    }

    // RF-21: la victoria la evalúa el servidor (ExtractionVictory dentro del
    // World); el cliente nunca decide. Aquí se comprueba que el estado de
    // victoria es consultable sin depender del cliente.

    @Test
    void laVictoriaEsConsultableENoSeDecideEnElCliente() {
        // Estado inicial: sin cuenta, sin súbita, sin finished.
        assertFalse(world.victory().isCountdownActive());
        assertFalse(world.victory().isInSuddenDeath());
        assertFalse(world.victory().isFinished());
        assertEquals(ExtractionVictory.NO_LEADER, world.victory().winnerId());
    }
}