package ve.ucab.crystalheist.rules;

/**
 * Interruptores de las mecánicas extra M1-M9 (doc 16 §2). Cada mecánica vive
 * detrás de un flag y el {@code World} la consulta en un único punto: con
 * {@link #NONE} y mutador {@link Mutator#NONE} el juego se comporta
 * exactamente como pide el PDF (regla dura de F4). <b>El servidor decide</b>;
 * el cliente solo los muestra.
 *
 * <p>Para no multiplicar las pruebas automáticas se prueban {@link #NONE},
 * {@link #DEFAULT} y cada flag por separado, no todas las combinaciones (doc
 * 16 §2). La compuerta arcade —qué mecánica queda encendida por defecto— la
 * decide el equipo humano en playtest (doc 16 §1 y §3): la IA no puede jugar,
 * así que {@link #DEFAULT} es una propuesta de partida documentada, no una
 * decisión de balance.</p>
 *
 * @param noise M1 — disparar y usar habilidades hace ruido que atrae guardias
 * @param surge M2 — el Núcleo se sobrecarga: ráfaga de cristales y alarma
 * @param mutators M3 — se puede elegir mutador en el lobby
 * @param leaderMark M4 — el que va ganando se marca como objetivo
 * @param bigCrystal M5 — aparece un cristal mayor (vale 3, pesa 3)
 * @param barrels M6 — hay barriles explosivos
 * @param guardVariety M7 — los guardias tienen variedad (sabueso, cámara)
 * @param awards M8 — al cerrar la partida se calculan premios y rango
 * @param dash M9 — esquiva: un salto corto con cooldown
 */
public record Features(boolean noise, boolean surge, boolean mutators,
                       boolean leaderMark, boolean bigCrystal, boolean barrels,
                       boolean guardVariety, boolean awards, boolean dash) {

    /**
     * Todas apagadas: el Modo Extracción del PDF, idéntico (checklist doc 16
     * §9 y regla dura de F4). Es el default de una partida normal.
     */
    public static final Features NONE =
            new Features(false, false, false, false, false, false, false, false, false);

    /**
     * Propuesta de partida para la compuerta arcade: las mecánicas de las
     * prioridades 1-5 del doc 16 §7 (mutadores, ruido, sobrecarga, líder
     * marcado y premios) que no arriesgan el balance. Las de las prioridades
     * 6-9 (cristal mayor, barriles, guardias con variedad, esquiva) quedan
     * apagadas hasta que el playtest las valide. El equipo humano ajusta estos
     * defaults tras jugar (doc 16 §3); se anota el cambio en
     * {@code docs/decisiones.md}.
     */
    public static final Features DEFAULT =
            new Features(true, true, true, true, false, false, false, true, false);

    /**
     * Serializa los nueve interruptores en un entero de 9 bits para el
     * protocolo V6 ({@code SetMatchOptions}, {@code RoomUpdate} y {@code
     * MatchStart}): bit 0 = {@code noise}, bit 1 = {@code surge}, bit 2 =
     * {@code mutators}, bit 3 = {@code leaderMark}, bit 4 = {@code
     * bigCrystal}, bit 5 = {@code barrels}, bit 6 = {@code guardVariety},
     * bit 7 = {@code awards}, bit 8 = {@code dash}.
     *
     * @return máscara de 9 bits (0..511)
     */
    public int mask() {
        int m = 0;
        if (noise) {
            m |= 1;
        }
        if (surge) {
            m |= 1 << 1;
        }
        if (mutators) {
            m |= 1 << 2;
        }
        if (leaderMark) {
            m |= 1 << 3;
        }
        if (bigCrystal) {
            m |= 1 << 4;
        }
        if (barrels) {
            m |= 1 << 5;
        }
        if (guardVariety) {
            m |= 1 << 6;
        }
        if (awards) {
            m |= 1 << 7;
        }
        if (dash) {
            m |= 1 << 8;
        }
        return m;
    }

    /**
     * Deserializa una máscara de {@link #mask()}; los bits por encima de
     * bit 8 se ignoran (un emisor nuevo que añada flags no rompe a los
     * receptores viejos).
     *
     * @param mask entero con la máscara de bits (se usan solo 0..8)
     * @return los {@code Features} que representa
     */
    public static Features fromMask(int mask) {
        return new Features(
                (mask & 1) != 0,
                (mask & (1 << 1)) != 0,
                (mask & (1 << 2)) != 0,
                (mask & (1 << 3)) != 0,
                (mask & (1 << 4)) != 0,
                (mask & (1 << 5)) != 0,
                (mask & (1 << 6)) != 0,
                (mask & (1 << 7)) != 0,
                (mask & (1 << 8)) != 0);
    }
}