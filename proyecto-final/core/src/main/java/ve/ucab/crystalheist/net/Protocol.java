package ve.ucab.crystalheist.net;

/**
 * Constantes del protocolo binario cliente-servidor (doc 04 §4).
 *
 * <p>El framing de cada mensaje es {@code [int longitud][byte tipo][payload]}:
 * un entero big-endian con el número de bytes que le siguen (el byte de tipo
 * más el payload), seguido de esos bytes. Todo mensaje cabe en un máximo de
 * {@link #MAX_MESSAGE_BYTES} bytes y se codifica con
 * {@link java.io.DataOutputStream}/{@link java.io.DataInputStream}: está
 * prohibido
 * {@link java.io.ObjectOutputStream} (regla 7 de {@code AGENTS.md}).</p>
 *
 * <p>Cualquier cambio de mensaje sube {@link #VERSION} y actualiza los docs
 * 04 y 15 (sección 4 de {@code docs/PROMPT-F2.md}).</p>
 */
public final class Protocol {

    /**
     * Versión del protocolo (decisiones.md): 1 en F2; 2 en la fase 4 al
     * añadir {@code seed} a {@code RoomUpdate} (el lobby muestra la semilla);
     * 3 en la fase 5 al añadir {@code SERVIDOR_CERRADO} a {@code ErrorCode}
     * (el anfitrión LAN avisa a los demás al cerrar la partida); 4 en la fase 1
     * de F3 al añadir {@code crystals[]} y {@code carried} al {@code Snapshot}
     * (los cristales y el inventario viajan en el snapshot); 5 en la fase 7 de
     * F3 al añadir los mensajes de salas múltiples ({@code QuickPlay},
     * {@code CreateRoom}, {@code JoinRoom}, {@code ListRooms}, {@code RoomList}
     * y {@code Rematch}) y {@code visibility} a {@code RoomUpdate}; 6 en la
     * fase 5 de F4 (contrato V6 completo, doc {@code 16} §2 y §6): los ocho
     * eventos de las mecánicas M1-M9, {@code SetMatchOptions}, {@code
     * devMode} en {@code HelloAccepted}, las opciones (mutador e
     * interruptores) en {@code RoomUpdate} y {@code MatchStart}, el tipo de
     * bonus en {@code BONUS_PICKED}/{@code BONUS_SPAWNED} y las stats
     * ampliadas (muertes, bloques rotos, daño) del {@code MatchEnd}; 7 en la
     * fase 7 de F4 (M5, doc {@code 16} §M5): el {@code SnapshotCrystal}
     * viaja con {@code kind} (1 = normal, 3 = mayor de la sobrecarga) y el
     * {@code carried} del {@code SnapshotHero} pasa a ser <b>unidades de
     * peso</b> (el cristal mayor cuenta 3, así el halo «brilla como tres»
     * sin lógica en el cliente); 8 en la fase 8 de F4 (M9, doc {@code 16}
     * §M9): el mensaje {@code DashIntent} (salto corto, sin payload — el
     * servidor valida clase, peso y cooldown). Los eventos {@code
     * DASH_USED} y {@code AWARDS_COMPUTED} ya viajaban definidos desde V6;
     * esta versión solo añade el mensaje de esquiva; 9 en la fase 9 de F4
     * (M6/M7, doc {@code 16} §M6-§M7): el código de tile 4 (barril
     * explosivo, {@code ExplosiveBarrel}) en la cuadrícula de {@code
     * MatchStart}, el campo {@code kind} (0 = guardia común, 1 = sabueso)
     * en cada {@code SnapshotGuard} y el arreglo {@code cameras[]} del
     * {@code Snapshot} (cámaras de seguridad con el ángulo de su cono). El
     * evento {@code BARREL_EXPLODED} ya viajaba definido desde V6.
     */
    public static final int VERSION = 9;

    /** Límite de tamaño por mensaje (64 KB, doc 04 §4). */
    public static final int MAX_MESSAGE_BYTES = 64 * 1024;

    private Protocol() {
    }
}
