package safehome;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SafeHomeTest {

    private CerebroHogar cerebro;
    private TerminalUsuario principal;
    private TerminalUsuario secundaria;

    @BeforeEach
    void preparar() {
        cerebro = CerebroHogar.conectarConNodoMaestro();
        if (cerebro.getUltimaOperacionEfectuada() != null) {
            cerebro.deshacerUltimaOperacion();
        }
        principal = new TerminalUsuario("Principal");
        secundaria = new TerminalUsuario("Secundaria");
        cerebro.conectarTerminalPrincipal(principal);
        cerebro.conectarTerminalSecundaria(secundaria);
    }

    @Test
    void conectarConNodoMaestroDevuelveSiempreLaMismaInstancia() {
        assertSame(cerebro, CerebroHogar.conectarConNodoMaestro());
    }

    @Test
    void ejecutarOrdenEnciendeLaLuzYGuardaLaUltimaOperacion() {
        Luz luz = new Luz("luz-sala", cerebro);
        Orden orden = new EncenderLuzOrden(luz);

        cerebro.ejecutarOrden(orden);

        assertTrue(luz.isEncendida());
        assertSame(orden, cerebro.getUltimaOperacionEfectuada());
    }

    @Test
    void deshacerRestauraSoloLaUltimaOperacionEfectuada() {
        Luz luz = new Luz("luz-sala", cerebro);
        Termostato termostato = new Termostato("termostato-sala", cerebro, 22);
        cerebro.ejecutarOrden(new EncenderLuzOrden(luz));
        Orden ajuste = new AjustarTermostatoOrden(termostato, 28);
        cerebro.ejecutarOrden(ajuste);

        cerebro.deshacerUltimaOperacion();

        assertTrue(luz.isEncendida(), "La luz no debe cambiar: ya no es la última orden");
        assertEquals(22, termostato.getTemperatura());
        assertNull(cerebro.getUltimaOperacionEfectuada());
    }

    @Test
    void lasDosTerminalesRecibenLaNotificacionAlCambiarUnDispositivo() {
        Cerradura puerta = new Cerradura("puerta-principal", cerebro);

        cerebro.ejecutarOrden(new BloquearPuertaOrden(puerta));

        assertEquals("Dispositivo puerta-principal -> BLOQUEADA", principal.getUltimaAlerta());
        assertEquals("Dispositivo puerta-principal -> BLOQUEADA", secundaria.getUltimaAlerta());
    }

    @Test
    void deshacerTambienNotificaALasDosTerminales() {
        Cerradura puerta = new Cerradura("puerta-principal", cerebro);
        cerebro.ejecutarOrden(new BloquearPuertaOrden(puerta));

        cerebro.deshacerUltimaOperacion();

        assertFalse(puerta.isBloqueada());
        assertEquals("Dispositivo puerta-principal -> DESBLOQUEADA", principal.getUltimaAlerta());
        assertEquals("Dispositivo puerta-principal -> DESBLOQUEADA", secundaria.getUltimaAlerta());
    }

    @Test
    void noNotificaSiElEstadoDelDispositivoNoCambia() {
        Luz luz = new Luz("luz-sala", cerebro, false);

        cerebro.ejecutarOrden(new ApagarLuzOrden(luz));

        assertFalse(luz.isEncendida());
        assertNull(principal.getUltimaAlerta());
        assertNull(secundaria.getUltimaAlerta());
    }

    @Test
    void unaOrdenNoPuedeEjecutarseDosVeces() {
        Luz luz = new Luz("luz-sala", cerebro);
        EncenderLuzOrden orden = new EncenderLuzOrden(luz);
        orden.ejecutar();

        assertThrows(IllegalStateException.class, orden::ejecutar);
    }
}
