package ve.ucab.crystalheist.client;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import java.nio.file.Path;

/**
 * Arranque de escritorio: menú Solo/Online ({@link MainView}); en solo
 * delega en la vista de F1 ({@link GameView}) sin tocarla, y en online
 * abre la sesión de red ({@link OnlineView}).
 *
 * <pre>
 * java -jar client/target/client.jar                                  # menú
 * java -jar client/target/client.jar --mode online --name Ana         # directo a red
 * java -jar client/target/client.jar --host 203.0.113.10 --key abc --mode online
 * </pre>
 *
 * <p>Los defaults pueden fijarse en {@code client.properties} (ver
 * {@code client.properties.example}); los argumentos los anulan.</p>
 */
public final class DesktopLauncher {

    /** Resolución de la ventana; coincide con las capturas del moodboard (D5). */
    static final int WINDOW_WIDTH = 768;
    static final int WINDOW_HEIGHT = 448;

    /** Archivo de propiedades en el directorio de trabajo (opcional). */
    static final Path PROPERTIES_FILE = Path.of("client.properties");

    /**
     * Tope de cuadros por segundo. Sin esto, cuando el vsync no existe
     * (Xvfb, software GL, algunos drivers) el bucle de render corre sin
     * límite y 3 clientes saturan las 4–5 CPU del equipo (medido: ~360 %
     * por cliente, 88 °C). A 60 FPS alcanza para la lógica del juego.
     */
    static final int FOREGROUND_FPS = 60;

    /** FPS cuando la ventana está minimizada o sin foco. */
    static final int IDLE_FPS = 15;

    private DesktopLauncher() {
    }

    /** @return la configuración de ventana (vsync + tope de FPS). */
    static Lwjgl3ApplicationConfiguration windowConfig() {
        Lwjgl3ApplicationConfiguration cfg = new Lwjgl3ApplicationConfiguration();
        cfg.setTitle("Crystal Heist");
        cfg.setWindowedMode(WINDOW_WIDTH, WINDOW_HEIGHT);
        cfg.setResizable(false);
        cfg.useVsync(true);
        cfg.setForegroundFPS(FOREGROUND_FPS);
        cfg.setIdleFPS(IDLE_FPS);
        return cfg;
    }

    /**
     * Punto de entrada del cliente de escritorio: carga la configuración
     * ({@code client.properties} + banderas), crea la ventana Lwjgl3 con
     * {@link MainView} y su configuración de ventana (768×448, vsync).
     *
     * @param args banderas de arranque (host, puerto, nombre, modo, clave, lag)
     */
    public static void main(String[] args) {
        LauncherConfig config = LauncherConfig.load(PROPERTIES_FILE, args);
        new Lwjgl3Application(new MainView(config), windowConfig());
        Gdx.app.log(DesktopLauncher.class.getName(),
                "ventana lista (" + WINDOW_WIDTH + "x" + WINDOW_HEIGHT + "), config: " + config);
    }
}
