package ve.ucab.crystalheist.ability;

import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.hero.Hero;

/**
 * Habilidad especial polimórfica (patrón Strategy, RF-06): cada clase de
 * héroe aporta su estrategia y el {@link Hero} no conoce los detalles. El
 * cooldown lo controla el {@code Hero}; el {@code World} es la única fuente
 * del tiempo (reloj inyectado, regla de oro 4).
 */
public interface SpecialAbility {

    /** @return el tipo de la habilidad (lo lleva el evento {@code AbilityUsed}). */
    AbilityType type();

    /**
     * Activa la habilidad. Solo se llama con el cooldown vencido.
     *
     * @param hero  el héroe dueño de la habilidad
     * @param world el mundo (retícula mutable, héroes, reloj, eventos)
     * @return true si la habilidad surtió efecto (un muro rechazado
     *         devuelve false y emite su propio evento de rechazo)
     */
    boolean activate(Hero hero, World world);
}
