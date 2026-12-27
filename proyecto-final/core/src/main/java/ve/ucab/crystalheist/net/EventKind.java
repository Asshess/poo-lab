package ve.ucab.crystalheist.net;

/**
 * Tipos de evento de juego que viajan en {@link GameEventMsg} (catálogo en
 * el doc 02 §6; en F2 se envían los que el {@code World} ya emite).
 */
public enum EventKind {

    /** Un héroe recibió daño (daño entre jugadores o de proyectil). */
    HERO_DAMAGED,
    /** Un héroe activó su habilidad especial. */
    ABILITY_USED,
    /** Un bloque destructible se rompió: la casilla pasó a piso. */
    BLOCK_DESTROYED,
    /** El muro artificial del Saboteador fue rechazado. */
    WALL_REJECTED,
    /** Un cristal nació del Núcleo de Energía (F3 fase 1; la posición viaja en el snapshot). */
    CRYSTAL_SPAWNED,
    /** Un héroe recogió un cristal suelto (F3 fase 1). */
    CRYSTAL_PICKED,
    /** Un héroe murió: su inventario se derrama en el sitio (F3 fase 2, RF-14). */
    HERO_DIED,
    /** Un héroe renació en su Spawn Point con invulnerabilidad (F3 fase 2, RF-17). */
    HERO_RESPAWNED,
    /** Un cristal quedó suelto por el derrame de su portador muerto (F3 fase 2). */
    CRYSTAL_DROPPED,
    /** Un héroe depositó cristales en su Zona de Escape (F3 fase 2, RF-11). */
    CRYSTAL_DEPOSITED,
    /** Un guardia detectó a un héroe y pasó a Persecución (F3 fase 3, RF-09). */
    GUARD_ALERTED,
    /** Un guardia perdió de vista a su objetivo y pasó a Búsqueda (F3 fase 3). */
    GUARD_LOST_TARGET,
    /** El Saboteador colocó una trampa explosiva (F3 fase 3, RF-06c). */
    TRAP_PLACED,
    /** Una trampa explotó al entrar un rival o un guardia (F3 fase 3, RF-16). */
    TRAP_EXPLODED,
    /** El Saboteador colocó un muro artificial (F3 fase 3, RF-06c): el
     *  cliente marca la casilla en su retícula local (dibujo y predicción). */
    WALL_PLACED,
    /** Un bloque roto soltó un bonus en el mapa (F3 fase 4, RF-18): posición
     *  y tipo viajan en el {@code Snapshot} ({@code bonuses[]}); el evento
     *  solo dispara el efecto de aparición. */
    BONUS_SPAWNED,
    /** Un héroe recogió un bonus (F3 fase 4, RF-19): el efecto ya se aplicó
     *  en el servidor y viaja en el estado del héroe del {@code Snapshot}
     *  ({@code camouflaged}, {@code boosterTicks}, {@code superchargeTicks}). */
    BONUS_PICKED,
    /** Arrancó la cuenta regresiva final (F3 fase 5, RF-22): {@code heroId}
     *  es el líder que depositó 10 cristales y debe conservarlos 10 s; el
     *  cliente muestra la cuenta a todos (la duración no viaja: es
     *  {@code GameConfig.FINAL_COUNTDOWN_SECONDS}). */
    COUNTDOWN_STARTED,
    /** La cuenta regresiva final se canceló (F3 fase 5, RF-22): {@code
     *  heroId} es el rival que robó en la zona del líder y su total bajó de
     *  10; el cliente limpia el aviso de cuenta. */
    COUNTDOWN_CANCELLED,
    /** Arrancó la muerte súbita (F3 fase 6; ambig. 3 de {@code 01} §3): el
     *  límite global {@code GameConfig.MATCH_SECONDS} terminó en empate y
     *  la prórroga de {@code GameConfig.SUDDEN_DEATH_SECONDS} segundos está
     *  activa. Sin payload (estado global; la duración la conoce
     *  {@code GameConfig} en los dos extremos); el cliente muestra el banner
     *  con reloj local, solo display. */
    SUDDEN_DEATH;

    /**
     * Devuelve el tipo que corresponde a un byte de red.
     *
     * @param code byte leído de la red
     * @return el tipo, o {@code null} si no existe
     */
    public static EventKind fromCode(int code) {
        if (code < 0 || code >= values().length) {
            return null;
        }
        return values()[code];
    }
}
