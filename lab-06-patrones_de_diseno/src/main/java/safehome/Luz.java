package safehome;

/**
 * Luz controlable por el sistema.
 */
public class Luz extends Dispositivo {

    private boolean encendida;

    public Luz(String id, CerebroHogar cerebro) {
        this(id, cerebro, false);
    }

    public Luz(String id, CerebroHogar cerebro, boolean encendidaInicial) {
        super(id, cerebro);
        this.encendida = encendidaInicial;
    }

    public void encender() {
        establecerEstado(true);
    }

    public void apagar() {
        establecerEstado(false);
    }

    public void establecerEstado(boolean nuevoEstado) {
        if (this.encendida == nuevoEstado) {
            return;
        }
        this.encendida = nuevoEstado;
        notificarCambio(encendida ? "ENCENDIDA" : "APAGADA");
    }

    public boolean isEncendida() {
        return encendida;
    }
}
