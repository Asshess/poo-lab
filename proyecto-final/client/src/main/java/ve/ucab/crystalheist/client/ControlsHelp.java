package ve.ucab.crystalheist.client;

import java.util.List;

/**
 * Pantalla de controles (F4 fase 4, {@code docs/plan/07} §6): la lista de
 * teclas del juego, visible en el menú de ajustes y en el lobby. Clase
 * <b>pura</b> (sin libGDX) para probar que la lista no se queda vacía y
 * contiene las teclas reales ({@code GameView.readInput}: WASD/flechas
 * mover, {@code J} disparar, {@code K} habilidad, {@code ESC} pausa/menú).
 */
public final class ControlsHelp {

    /**
     * Una línea de controles: tecla(s) y acción.
     *
     * @param keys   teclas (p. ej. {@code "WASD / flechas"})
     * @param action acción realizada (p. ej. {@code "Mover"})
     */
    public record Control(String keys, String action) {
    }

    private ControlsHelp() {
    }

    /**
     * @return los controles del juego, en orden de presentación (nunca vacío)
     */
    public static List<Control> controls() {
        return List.of(
                new Control("WASD / flechas", "Mover"),
                new Control("J", "Disparar"),
                new Control("K", "Habilidad"),
                new Control("ESC", "Pausa / menú"));
    }

    /**
     * @return una versión compacta en una sola línea (para el lobby, donde no
     *         hay espacio para la lista completa)
     */
    public static String oneLiner() {
        return "WASD mover   J disparar   K habilidad   ESC menú";
    }
}