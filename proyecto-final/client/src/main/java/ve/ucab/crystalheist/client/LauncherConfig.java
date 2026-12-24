package ve.ucab.crystalheist.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Configuración de arranque del cliente: {@code --host}, {@code --port},
 * {@code --name}, {@code --mode} ({@code solo}, {@code online} o
 * {@code menu}) y {@code --key} (clave del servidor).
 *
 * <p>Los valores por defecto pueden venir de {@code client.properties}
 * en el directorio de trabajo (ver {@code client.properties.example});
 * los argumentos de línea de comandos los anulan. En F1 los argumentos
 * de red se aceptan pero no se usan (modo solo); el {@code --name} es el
 * nombre que aparece sobre el héroe y, en red, el que ve el servidor.</p>
 */
public record LauncherConfig(String host, int port, String name, String mode, String key) {

    static final String DEFAULT_HOST = "localhost";
    static final int DEFAULT_PORT = 5555;
    static final String DEFAULT_NAME = "Jugador";
    static final String DEFAULT_MODE = "menu";
    static final String DEFAULT_KEY = "";

    /**
     * Parsea argumentos {@code --clave valor}; los desconocidos se ignoran.
     * Sin archivo de propiedades: defaults de fábrica.
     */
    public static LauncherConfig parse(String[] args) {
        return parse(new Properties(), args);
    }

    /**
     * Defaults desde un archivo de propiedades (los que falten, de
     * fábrica) anulados por los argumentos.
     *
     * <p>Claves soportadas del archivo: {@code host}, {@code port},
     * {@code name}, {@code mode}, {@code key}.</p>
     *
     * @param args argumentos de línea de comandos
     */
    public static LauncherConfig parse(Properties base, String[] args) {
        String host = base.getProperty("host", DEFAULT_HOST);
        int port = parseInt(base.getProperty("port", String.valueOf(DEFAULT_PORT)), DEFAULT_PORT);
        String name = base.getProperty("name", DEFAULT_NAME);
        String mode = base.getProperty("mode", DEFAULT_MODE);
        String key = base.getProperty("key", DEFAULT_KEY);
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
                case "--mode" -> {
                    mode = args[i + 1];
                    i++;
                }
                case "--key" -> {
                    key = args[i + 1];
                    i++;
                }
                default -> {
                    // argumento desconocido: se ignora
                }
            }
        }
        return new LauncherConfig(host, port, name, mode, key);
    }

    /**
     * Carga {@code client.properties} del directorio de trabajo (si existe)
     * y aplica los argumentos encima. Si el archivo no existe o no se puede
     * leer, se usan los defaults.
     *
     * @param file ruta del archivo de propiedades (p. ej. {@code client.properties})
     */
    public static LauncherConfig load(Path file, String[] args) {
        Properties props = new Properties();
        if (Files.isRegularFile(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                props.load(in);
            } catch (IOException e) {
                // archivo ilegible: se ignoran sus defaults
            }
        }
        return parse(props, args);
    }

    /** @return true si el arranque pidió modo online (salta el menú). */
    public boolean isOnline() {
        return "online".equalsIgnoreCase(mode);
    }

    /** @return true si el arranque pidió modo solo (salta el menú). */
    public boolean isSolo() {
        return "solo".equalsIgnoreCase(mode);
    }

    private static int parseInt(String raw, int fallback) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
