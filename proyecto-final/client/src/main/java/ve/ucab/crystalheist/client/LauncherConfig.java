package ve.ucab.crystalheist.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import ve.ucab.crystalheist.net.ConnectionTarget;

/**
 * Configuración de arranque del cliente: {@code --host}, {@code --port},
 * {@code --name}, {@code --mode} ({@code solo}, {@code online},
 * {@code host} o {@code menu}), {@code --key} (clave del servidor) y
 * {@code --lag} (latencia simulada de ida y vuelta en ms; 0 = real).
 *
 * <p>Los valores por defecto pueden venir de {@code client.properties}
 * en el directorio de trabajo (ver {@code client.properties.example});
 * los argumentos de línea de comandos los anulan. Se aceptan también los
 * nombres de {@code docs/plan/13} ({@code online.host}, {@code online.port},
 * {@code online.serverPassword}, {@code lan.port}, {@code player.name})
 * como alias de {@code host}, {@code port}, {@code key} y {@code name}.</p>
 */
public record LauncherConfig(String host, int port, String name, String mode, String key,
        long lagMillis) {

    static final String DEFAULT_HOST = "localhost";
    static final int DEFAULT_PORT = 5555;
    static final String DEFAULT_NAME = "Jugador";
    static final String DEFAULT_MODE = "menu";
    static final String DEFAULT_KEY = "";
    static final long DEFAULT_LAG_MILLIS = 0L;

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
     * <p>Claves soportadas del archivo: {@code host} (alias
     * {@code online.host}), {@code port} (alias {@code online.port} y
     * {@code lan.port}), {@code name} (alias {@code player.name}),
     * {@code mode}, {@code key} (alias {@code online.serverPassword}) y
     * {@code lag}.</p>
     *
     * @param base propiedades base (p. ej. {@code client.properties})
     * @param args argumentos de línea de comandos
     * @return la configuración resultante
     */
    public static LauncherConfig parse(Properties base, String[] args) {
        String host = firstProperty(base, DEFAULT_HOST,
                "host", "online.host");
        int port = parseInt(firstProperty(base, String.valueOf(DEFAULT_PORT),
                "port", "online.port", "lan.port"), DEFAULT_PORT);
        String name = firstProperty(base, DEFAULT_NAME,
                "name", "player.name");
        String mode = base.getProperty("mode", DEFAULT_MODE);
        String key = firstProperty(base, DEFAULT_KEY,
                "key", "online.serverPassword");
        long lag = parseLong(base.getProperty("lag", String.valueOf(DEFAULT_LAG_MILLIS)),
                DEFAULT_LAG_MILLIS);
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
                case "--lag" -> {
                    lag = Math.max(0L, Long.parseLong(args[i + 1]));
                    i++;
                }
                default -> {
                    // argumento desconocido: se ignora
                }
            }
        }
        return new LauncherConfig(host, port, name, mode, key, lag);
    }

    private static String firstProperty(Properties props, String fallback, String... names) {
        for (String name : names) {
            String value = props.getProperty(name);
            if (value != null) {
                return value;
            }
        }
        return fallback;
    }

    /**
     * Carga {@code client.properties} del directorio de trabajo (si existe)
     * y aplica los argumentos encima. Si el archivo no existe o no se puede
     * leer, se usan los defaults.
     *
     * @param file ruta del archivo de propiedades (p. ej. {@code client.properties})
     * @param args argumentos de línea de comandos
     * @return la configuración resultante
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

    /** @return true si el arranque pide alojar la partida en esta PC (LAN). */
    public boolean isHost() {
        return "host".equalsIgnoreCase(mode);
    }

    /** @return true si la latencia simulada está activa ({@code --lag}). */
    public boolean hasSimulatedLag() {
        return lagMillis > 0;
    }

    /**
     * Copia esta configuración cambiando el destino de conexión (lo que
     * produce el menú Online/LAN o el botón "Alojar partida").
     *
     * @param newHost host o IP del servidor
     * @param newPort puerto TCP
     * @param newKey clave del servidor (vacía si no se usa)
     * @return la nueva configuración (mismo nombre, modo y lag)
     */
    public LauncherConfig withConnection(String newHost, int newPort, String newKey) {
        return new LauncherConfig(newHost, newPort, name, mode, newKey, lagMillis);
    }

    /**
     * Destino de conexión que corresponde a esta configuración: modo local
     * si el host es {@code localhost} o {@code 127.0.0.1}, otro en caso
     * contrario (el menú de conexión construye el modo explícito).
     *
     * @return el destino de red
     */
    ConnectionTarget connectionTarget() {
        boolean local = ConnectionTarget.LOCAL_HOST.equalsIgnoreCase(host)
                || "127.0.0.1".equals(host);
        return local ? ConnectionTarget.local(port) : ConnectionTarget.other(host, port);
    }

    private static int parseInt(String raw, int fallback) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static long parseLong(String raw, long fallback) {
        try {
            return Math.max(0L, Long.parseLong(raw.trim()));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
