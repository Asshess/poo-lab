package safehome;

/**
 * Termostato controlable por el sistema.
 */
public class Termostato extends Dispositivo {

    private int temperatura;

    public Termostato(String id, CerebroHogar cerebro) {
        this(id, cerebro, 22);
    }

    public Termostato(String id, CerebroHogar cerebro, int temperaturaInicial) {
        super(id, cerebro);
        this.temperatura = temperaturaInicial;
    }

    public void ajustarTemperatura(int nuevaTemperatura) {
        if (this.temperatura == nuevaTemperatura) {
            return;
        }
        this.temperatura = nuevaTemperatura;
        notificarCambio(temperatura + "°C");
    }

    public int getTemperatura() {
        return temperatura;
    }
}
