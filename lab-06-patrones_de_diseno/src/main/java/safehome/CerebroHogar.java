package safehome;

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
            throw new IllegalArgumentException("la terminal principal es obligatoria");
        }
        this.terminalPrincipal = terminal;
    }

    public void conectarTerminalSecundaria(ObservadorTerminal terminal) {
        if (terminal == null) {
            throw new IllegalArgumentException("la terminal secundaria es obligatoria");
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
            throw new IllegalArgumentException("la orden es obligatoria");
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