package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.guard.GuardStateType;
import ve.ucab.crystalheist.net.HeroState;

/**
 * Tests de la parte pura de {@link OnlineView}: la opacidad con la que se
 * dibuja cada héroe (DoD fase 3, punto 7: el héroe dormido se ve translúcido),
 * los signos de alerta de guardia (F3 fase 6, S9 de 07 simple) y la
 * estimación del cooldown del HUD (F3 fase 6).
 */
class OnlineViewTest {

    /**
     * Regresión (en vivo, F2 fase 3): la opacidad se decidía con
     * {@code alive}, pero un héroe dormido sigue vivo; debe decidirse por
     * estado para que DORMANT quede translúcido.
     */
    @Test
    void heroeDormidoOMuertoSeDibujaTranslúcidoYActivoOpaco() {
        assertEquals(1f, OnlineView.alphaFor(HeroState.ACTIVE), 1e-6f);
        assertEquals(0.4f, OnlineView.alphaFor(HeroState.DORMANT), 1e-6f,
                "el héroe dormido debe verse translúcido");
        assertEquals(0.4f, OnlineView.alphaFor(HeroState.DEAD), 1e-6f,
                "el héroe muerto debe verse translúcido");
    }

    // F3 fase 6 (S9 de 07 en su versión simple): el signo de alerta refleja
    // el estado del guardia que ya viaja en el snapshot. Caso que la viola:
    // un guardia en Patrulla con signo (ruido visual permanente) o un
    // guardia en Persecución sin signo (la alerta que debe gritar no se ve);
    // el que la cumple: «!» en Persecución, «?» en Búsqueda, nada en
    // Patrulla.

    @Test
    void elSignoDeAlertaReflejaElEstadoDelGuardia() {
        assertEquals('!', OnlineView.symbolFor(GuardStateType.CHASE),
                "en Persecución el guardia debe gritar «!»");
        assertEquals('?', OnlineView.symbolFor(GuardStateType.SEARCH),
                "en Búsqueda el guardia muestra «?»");
        assertEquals('\0', OnlineView.symbolFor(GuardStateType.PATROL),
                "en Patrulla no hay alerta que mostrar");
        assertEquals('\0', OnlineView.symbolFor(null),
                "sin estado no se dibuja signo");
    }

    // F3 fase 6: la barra de cooldown del HUD online es una estimación
    // display-only desde el último AbilityIntent enviado. Caso que la viola:
    // cooldown «negativo» o siempre listo sin haber pulsado; el que la
    // cumple: la cuenta resta segundos y se aplasta a [0, duración].

    @Test
    void elCooldownRestanteCuentaSegundosDesdeElUltimoEnvio() {
        assertEquals(0f, OnlineView.cooldownRemaining(8f, -1L, 5_000L), 1e-6f,
                "sin pulsación la habilidad está lista");
        assertEquals(5f, OnlineView.cooldownRemaining(8f, 1_000L, 4_000L), 1e-6f,
                "a los 3 s de un cooldown de 8 s restan 5");
        assertEquals(0f, OnlineView.cooldownRemaining(8f, 1_000L, 20_000L), 1e-6f,
                "vencido el cooldown no sigue restando");
        assertEquals(8f, OnlineView.cooldownRemaining(8f, 20_000L, 1_000L), 1e-6f,
                "un reloj hacia atrás no da negativos");
        assertEquals(0f, OnlineView.cooldownRemaining(0f, 1_000L, 2_000L), 1e-6f,
                "sin duración de cooldown la habilidad está siempre lista");
    }
}
