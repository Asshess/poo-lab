package ve.ucab.crystalheist.ability;

import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.event.TrapPlaced;
import ve.ucab.crystalheist.event.WallPlaced;
import ve.ucab.crystalheist.event.WallRejected;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Habilidad del Saboteador (RF-06c, decisión 6 + fase 3 de F3): una sola
 * activación (cooldown compartido de 10 s) con dos efectos que se validan
 * de forma independiente:
 *
 * <ol>
 *   <li><b>Muro artificial</b> en la casilla contigua en la dirección a la
 *       que mira: el {@code World} verifica con BFS que el mapa siga
 *       conectado (cada Spawn hacia el Núcleo y el Núcleo hacia la Zona de
 *       cada jugador) y con A* que ninguna ruta de patrulla quede cerrada
 *       (tarea 3.9); si se coloca se emite {@link WallPlaced} y si falla,
 *       {@link WallRejected} — el cliente marca la casilla en su retícula
 *       local en ambos casos.</li>
 *   <li><b>Trampa explosiva</b> en la propia casilla del Saboteador (RF-16,
 *       ambig. 4 de 01 §3): se activa con la entrada de un rival o guardia,
 *       explota con radio 1,5 y 35 de daño, no daña al dueño y sí a los
 *       guardias; al llenarse el tope de 3 activas se rechaza sin desalojo
 *       (igual que los muros) y emite {@link TrapPlaced} al colocarse.</li>
 * </ol>
 *
 * <p>La habilidad «surtió efecto» (y se emite {@code AbilityUsed}) si
 * <b>alguna</b> de las dos partes se colocó; el cooldown se consume al
 * intentar de todos modos (decisión F1-b). El nombre de la clase conserva
 * el de F1: el muro es la parte principal de la sabotaje.</p>
 */
public final class ArtificialWallAbility implements SpecialAbility {

    /** Tipo de habilidad: {@link AbilityType#ARTIFICIAL_WALL}. */
    @Override
    public AbilityType type() {
        return AbilityType.ARTIFICIAL_WALL;
    }

    /**
     * Intenta colocar las dos partes de la sabotaje (validadas de forma
     * independiente por el {@code World}): el muro artificial en la casilla
     * contigua a la que mira el Saboteador y la trampa explosiva en su propia
     * casilla. Emite {@code WallPlaced} o {@code WallRejected} según el muro.
     *
     * @param hero saboteador que activa la habilidad
     * @param world mundo donde se coloca y valida la conectividad
     * @return {@code true} si al menos una de las dos partes se colocó
     */
    @Override
    public boolean activate(Hero hero, World world) {
        Vec2 cell = world.wallTargetCell(hero);
        boolean wallOk = world.tryPlaceArtificialWall(cell);
        if (wallOk) {
            // El cliente necesita la casilla para marcar su retícula local
            // (dibujo y predicción); sin este evento el muro sería invisible
            // en modo online (F3 fase 3).
            world.emitEvent(new WallPlaced(hero.id(), (int) cell.x(), (int) cell.y()));
        } else {
            world.emitEvent(new WallRejected(hero.id(), (int) cell.x(), (int) cell.y()));
        }
        boolean trapOk = world.tryPlaceTrap(hero);
        return wallOk || trapOk;
    }
}