package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import ve.ucab.crystalheist.event.AbilityUsed;
import ve.ucab.crystalheist.event.BlockDestroyed;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.WallRejected;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.map.ArtificialWall;
import ve.ucab.crystalheist.map.MapIntegrityException;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.WorldMap;
import org.junit.jupiter.api.Test;

/**
 * Tests de la {@link LocalSession}: el puente entre el input del jugador y
 * el {@code World} (F1 fase 3). Todo con reloj inyectado: el dt de cada
 * {@code advance} es el tiempo; sin {@code Thread.sleep} ni reloj del
 * sistema.
 */
class LocalSessionTest {

    private static final float TICK = LocalSession.TICK_SECONDS;

    /**
     * Pasillo ancho (31×5) sin bloques: libre para mover, disparar y pausar.
     * Ancho suficiente para que un proyectil a 20 c/s siga en vuelo toda la
     * ventana de los tests de cadencia.
     */
    private static final String MAPA_ABIERTO = """
            ###############################
            #.............................#
            #.a............C...1..........#
            #.............................#
            ###############################
            """;

    /** Mismo pasillo con un bloque destructible justo a la derecha del spawn. */
    private static final String MAPA_CON_BLOQUE = """
            ###############################
            #.............................#
            #.a+...........C...1..........#
            #.............................#
            ###############################
            """;

    private static WorldMap mapa(String texto) {
        try {
            return MapLoader.load(new StringReader(texto));
        } catch (MapIntegrityException e) {
            throw new IllegalStateException("mapa de prueba inválido: " + e.getMessage(), e);
        }
    }

    private static LocalSession sesion(HeroClass clase, String textoMapa) {
        return new LocalSession(clase, "Ana", mapa(textoMapa), 42L);
    }

    private static InputState dir(float x, float y) {
        return new InputState(x, y, false, false, false);
    }

    private static final InputState DISPARO = new InputState(0f, 0f, true, false, false);

    @Test
    void elHeroNaceEnElSpawnConLaClaseElegida() {
        LocalSession session = sesion(HeroClass.TANK, MAPA_ABIERTO);
        Hero hero = session.hero();
        assertEquals(140, hero.hp(), "el Tanque nace con el HP de GameConfig");
        assertEquals(HeroClass.TANK, hero.heroClass());
        assertEquals("Ana", hero.name());
        assertTrue(session.world().isWalkable(
                (int) hero.position().x(), (int) hero.position().y()),
                "el spawn debe ser pisable");
    }

    @Test
    void moverConDDesplazaAlHeroHaciaLaDerecha() {
        LocalSession session = sesion(HeroClass.SHOOTER, MAPA_ABIERTO);
        float xInicial = session.hero().position().x();
        for (int i = 0; i < 30; i++) {
            session.advance(TICK, dir(1f, 0f));
        }
        float recorrido = session.hero().position().x() - xInicial;
        assertTrue(recorrido > 2f,
                "30 ticks a la derecha deben mover al héroe más de 2 casillas (recorrido: "
                        + recorrido + ")");
    }

    @Test
    void sinInputElMundoIgualmenteAvanza() {
        LocalSession session = sesion(HeroClass.SHOOTER, MAPA_ABIERTO);
        for (int i = 0; i < 10; i++) {
            session.advance(TICK, InputState.NONE);
        }
        assertEquals(10, session.world().tickCount(),
                "cada advance con un dt de un tick debe correr exactamente un tick");
    }

    @Test
    void elAcumuladorCorreMasDeUnTickCuandoElDeltaEsMayor() {
        LocalSession session = sesion(HeroClass.SHOOTER, MAPA_ABIERTO);
        session.advance(3 * TICK, InputState.NONE);
        assertEquals(3, session.world().tickCount(),
                "un delta de 3 ticks debe correr 3 ticks de una vez");
    }

    @Test
    void jDisparaUnProyectilEnLaDireccionDeMirada() {
        LocalSession session = sesion(HeroClass.SHOOTER, MAPA_ABIERTO);
        session.advance(TICK, dir(1f, 0f));  // mira a la derecha
        session.advance(TICK, DISPARO);     // J
        assertEquals(1, session.world().projectiles().size(),
                "una pulsación de J debe lanzar exactamente un proyectil");
        assertTrue(session.world().projectiles().get(0).isAlive(),
                "el proyectil debe seguir en vuelo un tick después");
    }

    @Test
    void elDisparoRespetaLaCadenciaDeLaClase() {
        LocalSession session = sesion(HeroClass.SHOOTER, MAPA_ABIERTO);
        session.advance(TICK, dir(1f, 0f));  // mira a la derecha
        session.advance(TICK, DISPARO);      // primer disparo
        assertTrue(session.hero().attackCooldown().remainingAt(session.world().now()) > 0f,
                "recién disparado, la cadencia no puede haber vencido");
        // 8 ticks más (0.27 s) manteniendo J: la cadencia del Tirador
        // (0.33 s) aún no venció; no debe haber un segundo proyectil.
        for (int i = 0; i < 8; i++) {
            session.advance(TICK, DISPARO);
        }
        assertEquals(1, session.world().projectiles().size(),
                "dentro de la cadencia no debe lanzarse un segundo proyectil");
        // 11 ticks más (hasta el tick 21): la cadencia venció en el tick 12
        // y el segundo disparo ya salió, pero el tercero (tick 22) aún no.
        for (int i = 0; i < 11; i++) {
            session.advance(TICK, DISPARO);
        }
        assertEquals(2, session.world().projectiles().size(),
                "vencida la cadencia, mantener J debe lanzar el segundo proyectil");
    }

    @Test
    void elDisparoRompeElBloqueYEmiteEvento() {
        LocalSession session = sesion(HeroClass.SHOOTER, MAPA_CON_BLOQUE);
        for (int i = 0; i < 15; i++) {
            session.advance(TICK, DISPARO);
        }
        assertFalse(session.world().tileAt(3, 2).isDestructible(),
                "el disparo sostenido debe romper el bloque contiguo");
        assertTrue(session.world().drainEvents().stream()
                .anyMatch(e -> e instanceof BlockDestroyed),
                "romper el bloque debe emitir BlockDestroyed");
    }

    @Test
    void kSostenidaNoReactivaLaHabilidadAntesDelCooldown() {
        LocalSession session = sesion(HeroClass.SABOTEUR, MAPA_CON_BLOQUE);
        // Mira a la derecha (hacia el bloque: celda no pisable) y mantiene
        // K pulsado: solo el primer fotograma cuenta y el muro se rechaza.
        for (int i = 0; i < 10; i++) {
            session.advance(TICK, new InputState(0f, 0f, false, true, false));
        }
        assertEquals(0, session.world().countArtificialWalls(),
                "el muro en una celda no pisable no debe colocarse");
        assertTrue(session.drainEvents().stream().anyMatch(e -> e instanceof WallRejected),
                "el muro rechazado debe emitir WallRejected");
        long ticks = session.world().tickCount();
        assertFalse(session.world().activateAbility(LocalSession.LOCAL_HERO_ID),
                "con el cooldown consumido, la segunda activación debe fallar");
        assertEquals(ticks, session.world().tickCount(),
                "activar la habilidad no debe avanzar el mundo");
    }

    @Test
    void kDelSaboteurColocaElMuroEnCeldaLibreContigua() {
        LocalSession session = sesion(HeroClass.SABOTEUR, MAPA_CON_BLOQUE);
        // Avanza un tick hacia abajo para que la celda contigua sea piso.
        session.advance(TICK, dir(0f, 1f));
        session.advance(TICK, new InputState(0f, 0f, false, true, false)); // K
        assertEquals(1, session.world().countArtificialWalls(),
                "el muro artificial debe colocarse en la celda contigua");
        assertTrue(session.world().tileAt(2, 3) instanceof ArtificialWall,
                "el tile de la celda contigua debe ser el muro");
        assertTrue(session.drainEvents().stream()
                .anyMatch(e -> e instanceof AbilityUsed),
                "colocar el muro debe emitir AbilityUsed");
    }

    @Test
    void escPausaElMundoYElProximoEscLoReanuda() {
        LocalSession session = sesion(HeroClass.SHOOTER, MAPA_ABIERTO);
        session.advance(TICK, InputState.NONE);
        session.advance(TICK, new InputState(0f, 0f, false, false, true)); // Esc
        assertTrue(session.isPaused(), "Esc debe pausar la partida");
        long ticksAlPausar = session.world().tickCount();
        // Con la pausa, mantener Esc pulsado no debe reanudar (a arista).
        session.advance(TICK, new InputState(0f, 0f, false, false, true));
        assertEquals(ticksAlPausar, session.world().tickCount(),
                "mantener Esc pulsado durante la pausa no debe reanudar");
        assertTrue(session.isPaused(), "seguir en pausa con Esc sostenido");
        session.advance(TICK, InputState.NONE); // suelta Esc
        session.advance(TICK, new InputState(0f, 0f, false, false, true)); // Esc de nuevo
        assertFalse(session.isPaused(), "el siguiente Esc debe reanudar");
        session.advance(TICK, InputState.NONE);
        assertEquals(ticksAlPausar + 1, session.world().tickCount(),
                "reanudado, el mundo vuelve a avanzar");
    }

    @Test
    void conElMundoEnPausaNingunaIntencionSeAplica() {
        LocalSession session = sesion(HeroClass.SHOOTER, MAPA_ABIERTO);
        session.advance(TICK, new InputState(0f, 0f, false, false, true)); // Esc
        float xAlPausar = session.hero().position().x();
        session.advance(TICK, new InputState(1f, 0f, true, true, false));
        assertEquals(xAlPausar, session.hero().position().x(),
                "con pausa, mover no debe tocar el mundo");
        assertEquals(0, session.world().projectiles().size(),
                "con pausa no debe crearse proyectil");
    }

    @Test
    void dosSesionesConLaMismaSemillaYElMismoInputSonIdenticas() {
        LocalSession a = sesion(HeroClass.TANK, MAPA_ABIERTO);
        LocalSession b = sesion(HeroClass.TANK, MAPA_ABIERTO);
        InputState[] secuencia = {
                dir(1f, 0f),
                new InputState(1f, 1f, true, false, false),
                new InputState(0f, 1f, true, true, false),
                InputState.NONE,
                new InputState(-1f, 0f, true, false, true),
                new InputState(0f, 0f, false, false, true),
        };
        for (int i = 0; i < 60; i++) {
            InputState input = secuencia[i % secuencia.length];
            a.advance(TICK, input);
            b.advance(TICK, input);
        }
        assertEquals(a.hero().position(), b.hero().position(),
                "misma semilla + mismo input = misma trayectoria (determinismo)");
        assertEquals(a.world().tickCount(), b.world().tickCount());
    }

    @Test
    void losTicksSeCuentanConElAcumuladorYNoConElRelojDelSistema() {
        LocalSession session = sesion(HeroClass.SHOOTER, MAPA_ABIERTO);
        float[] dts = {0.05f, 0.01f, 0.08f, 0.03f, 0.07f}; // 0.24 s en total
        for (float dt : dts) {
            session.advance(dt, dir(1f, 1f));
        }
        assertEquals(7, session.world().tickCount(),
                "0.24 s a 30 Hz caben 7 ticks enteros en el acumulador");
    }
}
