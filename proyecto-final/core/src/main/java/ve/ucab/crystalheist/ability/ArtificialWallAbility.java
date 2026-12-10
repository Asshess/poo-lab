package ve.ucab.crystalheist.ability;

import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.event.WallRejected;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Habilidad del Saboteador (RF-06c, decisión 6): coloca un muro artificial
 * en la casilla contigua en la dirección a la que mira. Antes de aceptar, el
 * {@code World} verifica con BFS que el mapa siga conectado (cada Spawn
 * hacia el Núcleo y el Núcleo hacia la Zona de cada jugador); si no, la
 * colocación se rechaza y se emite {@link WallRejected}.
 */
public final class ArtificialWallAbility implements SpecialAbility {

    @Override
    public AbilityType type() {
        return AbilityType.ARTIFICIAL_WALL;
    }

    @Override
    public boolean activate(Hero hero, World world) {
        Vec2 cell = world.wallTargetCell(hero);
        boolean ok = world.tryPlaceArtificialWall(cell);
        if (!ok) {
            world.emitEvent(new WallRejected(hero.id(), (int) cell.x(), (int) cell.y()));
        }
        return ok;
    }
}
