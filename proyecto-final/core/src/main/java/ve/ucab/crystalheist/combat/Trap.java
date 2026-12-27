package ve.ucab.crystalheist.combat;

import ve.ucab.crystalheist.model.Vec2;

/**
 * Trampa explosiva del Saboteador (RF-06c, RF-16, ambigüedad 4 de
 * {@code 01} §3): se coloca en la casilla del propio Saboteador y se
 * activa cuando <b>un rival o un guardia</b> entra en ella. Explota con
 * radio {@link ve.ucab.crystalheist.rules.GameConfig#TRAP_RADIUS} casillas
 * y {@link ve.ucab.crystalheist.rules.GameConfig#TRAP_DAMAGE} de daño: no
 * daña a su dueño, pero sí a los guardias (05 §5), que reaparecen en su
 * punto de patrulla a los 8 s.
 *
 * <p>Inmutable: la coloca el {@code ve.ucab.crystalheist.World} al activar
 * la habilidad y la retira al explotar (evento {@code TrapExploded}). El
 * dueño puede pararse encima sin riesgo (la trampa solo salta con rivales
 * y guardias).</p>
 *
 * @param id          identificador (los asigna el {@code World})
 * @param ownerHeroId id del Saboteador dueño (la explosión no le daña)
 * @param col         columna de la casilla colocada
 * @param row         fila de la casilla colocada
 */
public record Trap(int id, int ownerHeroId, int col, int row) {

    /** @return el centro de la casilla (referencia de la explosión). */
    public Vec2 center() {
        return new Vec2(col + 0.5f, row + 0.5f);
    }
}