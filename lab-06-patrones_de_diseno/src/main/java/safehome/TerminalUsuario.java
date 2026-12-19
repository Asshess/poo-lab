package safehome;

/**
 * Terminal de usuario que recibe las alertas del CerebroHogar.
 */
public class TerminalUsuario implements ObservadorTerminal {

    private final String nombre;
    private String ultimaAlerta;

    public TerminalUsuario(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre de la terminal es obligatorio");
        }
        this.nombre = nombre;
    }

    @Override
    public void recibirAlertaBinaria(String mensaje) {
        this.ultimaAlerta = mensaje;
        System.out.println("[Terminal " + nombre + "] Alerta binaria: " + mensaje);
    }

    public String getNombre() {
        return nombre;
    }

    public String getUltimaAlerta() {
        return ultimaAlerta;
    }
}
