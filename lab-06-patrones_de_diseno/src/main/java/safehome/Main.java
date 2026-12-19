package safehome;

public class Main {

    public static void main(String[] args) {
        CerebroHogar cerebro = CerebroHogar.conectarConNodoMaestro();
        CerebroHogar segundoIntento = CerebroHogar.conectarConNodoMaestro();
        System.out.println("instancia unica: " + (cerebro == segundoIntento));

        TerminalUsuario terminalPrincipal = new TerminalUsuario("principal");
        TerminalUsuario terminalSecundaria = new TerminalUsuario("secundaria");
        cerebro.conectarTerminalPrincipal(terminalPrincipal);
        cerebro.conectarTerminalSecundaria(terminalSecundaria);

        Luz luzSala = new Luz("luz-sala", cerebro);
        Termostato termostato = new Termostato("termostato-sala", cerebro);
        Cerradura puertaPrincipal = new Cerradura("puerta-principal", cerebro);

        cerebro.ejecutarOrden(new EncenderLuzOrden(luzSala));
        System.out.println("ultima operacion: " + cerebro.getUltimaOperacionEfectuada().getDescripcion());

        cerebro.ejecutarOrden(new AjustarTermostatoOrden(termostato, 26));
        System.out.println("ultima operacion: " + cerebro.getUltimaOperacionEfectuada().getDescripcion());

        cerebro.ejecutarOrden(new BloquearPuertaOrden(puertaPrincipal));
        System.out.println("ultima operacion: " + cerebro.getUltimaOperacionEfectuada().getDescripcion());

        System.out.println("deshaciendo solo la ultima operacion...");
        cerebro.deshacerUltimaOperacion();

        System.out.println("puerta bloqueada: " + puertaPrincipal.isBloqueada());
        System.out.println("luz encendida: " + luzSala.isEncendida());
        System.out.println("temperatura: " + termostato.getTemperatura() + " c");
        System.out.println("ultima operacion tras deshacer: " + cerebro.getUltimaOperacionEfectuada());
    }
}