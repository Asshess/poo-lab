package safehome;

/**
 * Demostración de los patrones Singleton, Command y Observer en SafeHome.
 */
public class Main {

    public static void main(String[] args) {
        CerebroHogar cerebro = CerebroHogar.conectarConNodoMaestro();
        CerebroHogar segundoIntento = CerebroHogar.conectarConNodoMaestro();
        System.out.println("Instancia única: " + (cerebro == segundoIntento));

        TerminalUsuario terminalPrincipal = new TerminalUsuario("Principal");
        TerminalUsuario terminalSecundaria = new TerminalUsuario("Secundaria");
        cerebro.conectarTerminalPrincipal(terminalPrincipal);
        cerebro.conectarTerminalSecundaria(terminalSecundaria);

        Luz luzSala = new Luz("luz-sala", cerebro);
        Termostato termostato = new Termostato("termostato-sala", cerebro);
        Cerradura puertaPrincipal = new Cerradura("puerta-principal", cerebro);

        cerebro.ejecutarOrden(new EncenderLuzOrden(luzSala));
        System.out.println("Última operación: " + cerebro.getUltimaOperacionEfectuada().getDescripcion());

        cerebro.ejecutarOrden(new AjustarTermostatoOrden(termostato, 26));
        System.out.println("Última operación: " + cerebro.getUltimaOperacionEfectuada().getDescripcion());

        cerebro.ejecutarOrden(new BloquearPuertaOrden(puertaPrincipal));
        System.out.println("Última operación: " + cerebro.getUltimaOperacionEfectuada().getDescripcion());

        System.out.println("Deshaciendo solo la última operación...");
        cerebro.deshacerUltimaOperacion();

        System.out.println("Puerta bloqueada: " + puertaPrincipal.isBloqueada());
        System.out.println("Luz encendida: " + luzSala.isEncendida());
        System.out.println("Temperatura: " + termostato.getTemperatura() + "°C");
        System.out.println("Última operación tras deshacer: " + cerebro.getUltimaOperacionEfectuada());
    }
}
