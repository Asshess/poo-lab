package ve.ucab.crystalheist.hero;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests de la jerarquía de héroes: la fábrica produce la clase pedida con
 * los stats del enunciado (§4.2) y el daño respeta las reglas de HP.
 */
class HeroTest {

    // Tarea 1.3: la fábrica crea las tres clases con stats distintos.

    @Test
    void laFabricaCreaLasTresClasesConSusStats() {
        Hero tirador = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, Vec2.ZERO);
        Hero tanque = HeroFactory.create(2, "Beto", HeroClass.TANK, Vec2.ZERO);
        Hero saboteador = HeroFactory.create(3, "Carmen", HeroClass.SABOTEUR, Vec2.ZERO);

        assertTrue(tirador instanceof Shooter);
        assertTrue(tanque instanceof Tank);
        assertTrue(saboteador instanceof Saboteur);

        assertEquals(GameConfig.SHOOTER_MAX_HP, tirador.maxHp());
        assertEquals(GameConfig.SHOOTER_BASE_SPEED, tirador.baseSpeed(), 0f);
        assertEquals(GameConfig.TANK_MAX_HP, tanque.maxHp());
        assertEquals(GameConfig.TANK_BASE_SPEED, tanque.baseSpeed(), 0f);
        assertEquals(GameConfig.SABOTEUR_MAX_HP, saboteador.maxHp());
        assertEquals(GameConfig.SABOTEUR_BASE_SPEED, saboteador.baseSpeed(), 0f);

        assertTrue(tirador.maxHp() != tanque.maxHp() || tirador.baseSpeed() != tanque.baseSpeed(),
                "los stats de clase deben diferir entre clases");
        assertEquals("Ana", tirador.name());
        assertEquals(1, tirador.id());
    }

    // Caso que cumple: el daño parcial reduce el HP sin matar.

    @Test
    void unDanioParcialReduceElHpSinMatar() {
        Hero hero = HeroFactory.create(1, "Ana", HeroClass.TANK, Vec2.ZERO);
        int antes = hero.hp();
        boolean mato = hero.takeDamage(10);
        assertFalse(mato);
        assertEquals(antes - 10, hero.hp());
        assertTrue(hero.isAlive());
    }

    // Caso que viola la expectativa contraria: el daño suficiente mata.

    @Test
    void unDanioSuficienteMataYElHpNoBajaDeCero() {
        Hero hero = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, Vec2.ZERO);
        boolean mato = hero.takeDamage(hero.maxHp() + 5);
        assertTrue(mato, "el daño igual o mayor al HP debe matar");
        assertEquals(0, hero.hp(), "el HP no puede quedar negativo");
        assertFalse(hero.isAlive());
    }

    @Test
    void unHeridoMuertoNoRecibeMasDanio() {
        Hero hero = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, Vec2.ZERO);
        hero.takeDamage(hero.maxHp());
        assertFalse(hero.takeDamage(10), "a un héroe muerto no se le vuelve a matar");
        assertEquals(0, hero.hp());
    }

    @Test
    void unDanioNegativoNoEsValido() {
        Hero hero = HeroFactory.create(1, "Ana", HeroClass.TANK, Vec2.ZERO);
        assertThrows(IllegalArgumentException.class, () -> hero.takeDamage(-1));
    }

    // El bounds del héroe es el AABB de GameConfig centrado en su posición.

    @Test
    void elBoundsEsElAabbDeConfigCentradoEnLaPosicion() {
        Hero hero = HeroFactory.create(1, "Ana", HeroClass.TANK, new Vec2(2.5f, 3.5f));
        var bounds = hero.bounds();
        float s = GameConfig.HERO_SIZE;
        assertEquals(2.5f - s / 2f, bounds.x(), 0f);
        assertEquals(3.5f - s / 2f, bounds.y(), 0f);
        assertEquals(s, bounds.width(), 0f);
        assertEquals(s, bounds.height(), 0f);
    }
}
