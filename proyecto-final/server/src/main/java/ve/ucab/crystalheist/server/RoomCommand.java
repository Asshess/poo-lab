package ve.ucab.crystalheist.server;

import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.model.Direction;
import ve.ucab.crystalheist.net.GameMode;
import ve.ucab.crystalheist.net.MapStyle;
import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.Mutator;

/**
 * Comandos de la sala (doc 04 §3, regla de hilos): los hilos de red no
 * tocan la sala directamente, meten un {@code RoomCommand} en la
 * {@code inbox} y el hilo de la sala lo procesa. Cada subtipo es un
 * {@code record} inmutable.
 */
public sealed interface RoomCommand {

    /**
     * Entrada de un cliente a la sala única (tras el {@code Hello} válido).
     * Si la sala está llena el cliente queda a la espera de un puesto.
     *
     * @param playerId id asignado por el servidor
     * @param name nombre visible validado
     */
    record Join(int playerId, String name) implements RoomCommand {
    }

    /** Elección de clase en el lobby. */
    record ChooseClassMsg(int playerId, HeroClass heroClass) implements RoomCommand {
    }

    /** Cambia el estado de listo de un jugador. */
    record ReadyToggleMsg(int playerId, boolean ready) implements RoomCommand {
    }

    /** Opciones de la partida; solo el anfitrión (lo verifica la sala). */
    record ConfigureMatchMsg(int playerId, MapStyle mapStyle, GameMode mode) implements RoomCommand {
    }

    /**
     * Opciones de F4: interruptores M1-M9 y mutador (V6, doc 16 §2); solo
     * el anfitrión (lo verifica la sala). El estilo de mapa y el modo viajan
     * en {@link ConfigureMatchMsg}.
     */
    record SetMatchOptionsMsg(int playerId, Features features, Mutator mutator) implements RoomCommand {
    }

    /** Intención de movimiento (bitmask de direcciones). */
    record MoveMsg(int playerId, int mask) implements RoomCommand {
    }

    /** Disparo primario en una dirección. */
    record ShootMsg(int playerId, Direction direction) implements RoomCommand {
    }

    /** Habilidad especial. */
    record AbilityMsg(int playerId) implements RoomCommand {
    }

    /**
     * Esquiva (F4 M9, doc 16 §M9; V8): el {@link ve.ucab.crystalheist.World}
     * valida interruptor, clase, peso y cooldown — la sala solo la reenvía.
     */
    record DashMsg(int playerId) implements RoomCommand {
    }

    /** Salida voluntaria (lobby: libera el puesto; partida: héroe dormido). */
    record LeaveMsg(int playerId) implements RoomCommand {
    }

    /**
     * Revancha (F3 fase 7, doc 15 §2): el jugador vuelve al lobby ya listo;
     * si los tres la piden, la sala arranca la cuenta. Solo tiene efecto en
     * lobby abierto (la sala lo verifica).
     */
    record RematchMsg(int playerId) implements RoomCommand {
    }

    /** El cliente se desconectó (cierre del socket, error de protocolo). */
    record Disconnect(int playerId) implements RoomCommand {
    }
}
