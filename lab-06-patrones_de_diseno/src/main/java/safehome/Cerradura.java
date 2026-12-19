package safehome;

public class Cerradura extends Dispositivo {

    private boolean bloqueada;

    public Cerradura(String id, CerebroHogar cerebro) {
        this(id, cerebro, false);
    }

    public Cerradura(String id, CerebroHogar cerebro, boolean bloqueadaInicial) {
        super(id, cerebro);
        this.bloqueada = bloqueadaInicial;
    }

    public void bloquear() {
        establecerBloqueada(true);
    }

    public void desbloquear() {
        establecerBloqueada(false);
    }

    public void establecerBloqueada(boolean nueva) {
        if (this.bloqueada == nueva) {
            return;
        }
        this.bloqueada = nueva;
        notificarCambio(bloqueada ? "bloqueada" : "desbloqueada");
    }

    public boolean isBloqueada() {
        return bloqueada;
    }
}