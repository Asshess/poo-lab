package ve.ucab.crystalheist.client;

/**
 * Configuración de arranque del cliente: {@code --host}, {@code --port} y
 * {@code --name}. Los valores por defecto apuntan a un relay local en el
 * puerto provisional (ver {@code docs/decisiones.md}).
 */
public record LauncherConfig(String host, int port, String name) {

    static final String DEFAULT_HOST = "localhost";
    static final int DEFAULT_PORT = 5555;
    static final String DEFAULT_NAME = "Jugador";

    /**
     * Parsea argumentos {@code --clave valor}; los desconocidos se ignoran.
     */
    public static LauncherConfig parse(String[] args) {
        String host = DEFAULT_HOST;
        int port = DEFAULT_PORT;
        String name = DEFAULT_NAME;
        for (int i = 0; i + 1 < args.length; i++) {
            switch (args[i]) {
                case "--host" -> {
                    host = args[i + 1];
                    i++;
                }
                case "--port" -> {
                    port = Integer.parseInt(args[i + 1]);
                    i++;
                }
                case "--name" -> {
                    name = args[i + 1];
                    i++;
                }
                default -> {
                    // argumento desconocido: el spike lo ignora
                }
            }
        }
        return new LauncherConfig(host, port, name);
    }
}
