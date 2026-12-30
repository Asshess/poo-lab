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
    SUDDEN_DEATH,

    // ---------------------------------------------------------------
    // F4 (contrato V6, doc 16 §6): eventos de las mecánicas M1-M9. Se
    // declaran todos juntos con el bump de versión; cada uno lo emite el
    // servidor desde la fase de F4 que implementa su mecánica.
    // ---------------------------------------------------------------

    /**
     * Un ruido sonó en el mapa (M1, doc 16 §6): {@code heroId} es quien lo
     * produjo (0 si es del entorno, p. ej. un bloque), {@code col}/{@code
     * row} el punto y {@code radius} el radio en casillas; {@code source}
     * codifica la fuente (1 disparo primario, 2 perforante, 3 embestida, 4
     * trampa, 5 bloque; 0 en el resto). El cliente dibuja ondas concéntricas
     * tenues. Lo emite la fase 6 de F4.
     */
    NOISE_EMITTED,
    /**
     * Aviso de sobrecarga inminente del Núcleo (M2, doc 16 §6):
     * {@code seconds} son los segundos restantes del aviso. El cliente
     * muestra el banner y la luz roja pulsante. Lo emite la fase 6 de F4.
     */
    SURGE_WARNING,
    /**
     * El Núcleo se sobrecargó (M2, doc 16 §6): ráfaga de cristales y
     * guardias en búsqueda hacia el centro. Sin payload (los cristales
     * viajan en el {@code Snapshot}). Lo emite la fase 6 de F4.
     */
    SURGE_FIRED,
    /**
     * Un héroe quedó marcado como líder (M4, doc 16 §6): {@code heroId} es
     * el marcado; el cliente le dibuja la flecha/marca. Lo emite la fase 7
     * de F4.
     */
    LEADER_MARKED,
    /**
     * El marca de líder se levantó (M4, doc 16 §6): el cliente lo limpia.
     * Sin payload. Lo emite la fase 7 de F4.
     */
    LEADER_CLEARED,
    /**
     * Un barril explosivo detonó (M6, doc 16 §6): {@code col}/{@code row}
     * la casilla. Lo emite la fase 9 de F4.
     */
    BARREL_EXPLODED,
    /**
     * Un héroe usó la esquiva (M9, doc 16 §6): {@code heroId} quien
     * esquiva. Lo emite la fase 8 de F4.
     */
    DASH_USED,
    /**
     * El servidor calculó los premios de la partida (M8, doc 16 §6):
     * {@code awards} lleva un {@link GameEventMsg.Award} por jugador. El
     * cliente muestra la pantalla de premios. Lo emite la fase 8 de F4.
     */
    AWARDS_COMPUTED;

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
