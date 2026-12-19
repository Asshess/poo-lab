package safehome;

/**
 * Nodo central de SafeHome.
 *
 * <p>Singleton: una sola instancia, obtenida con {@link #conectarConNodoMaestro()}.
 * Command: invoca órdenes y recuerda solo la última en {@code ultimaOperacionEfectuada}.
 * Observer: mantiene exactamente dos terminales manuales y les notifica los cambios.</p>
 *
 * <p>No usa colecciones ni arreglos: todos los estados se guardan en campos simples.</p>
 */
public class CerebroHogar {

    private static CerebroHogar instancia;

    private Orden ultimaOperacionEfectuada;
    private ObservadorTerminal terminalPrincipal;
    private ObservadorTerminal terminalSecundaria;

    private CerebroHogar() {
    }

    public static synchronized CerebroHogar conectarConNodoMaestro() {
        if (instancia == null) {
            instancia = new CerebroHogar();
        }
        return instancia;
    }

    public void conectarTerminalPrincipal(ObservadorTerminal terminal) {
        if (terminal == null) {
            throw new IllegalArgumentException("La terminal principal es obligatoria");
        }
        this.terminalPrincipal = terminal;
    }

    public void conectarTerminalSecundaria(ObservadorTerminal terminal) {
        if (terminal == null) {
            throw new IllegalArgumentException("La terminal secundaria es obligatoria");
        }
        this.terminalSecundaria = terminal;
    }

    public ObservadorTerminal getTerminalPrincipal() {
        return terminalPrincipal;
    }

    public ObservadorTerminal getTerminalSecundaria() {
        return terminalSecundaria;
    }

    public void ejecutarOrden(Orden orden) {
        if (orden == null) {
            throw new IllegalArgumentException("La orden es obligatoria");
        }
        orden.ejecutar();
        this.ultimaOperacionEfectuada = orden;
    }

    public void deshacerUltimaOperacion() {
        if (ultimaOperacionEfectuada == null) {
            return;
        }
        Orden orden = ultimaOperacionEfectuada;
        ultimaOperacionEfectuada = null;
        orden.deshacer();
    }

    public Orden getUltimaOperacionEfectuada() {
        return ultimaOperacionEfectuada;
    }

    public void notificarCambio(String mensaje) {
        if (terminalPrincipal != null) {
            terminalPrincipal.recibirAlertaBinaria(mensaje);
        }
        if (terminalSecundaria != null) {
            terminalSecundaria.recibirAlertaBinaria(mensaje);
        }
    }
}
