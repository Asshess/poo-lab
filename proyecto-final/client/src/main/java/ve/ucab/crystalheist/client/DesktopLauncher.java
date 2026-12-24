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
 * java -jar client/target/client.jar --host 10.9.0.1 --key abc --mode online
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

    private DesktopLauncher() {
    }

    public static void main(String[] args) {
        LauncherConfig config = LauncherConfig.load(PROPERTIES_FILE, args);
        Lwjgl3ApplicationConfiguration cfg = new Lwjgl3ApplicationConfiguration();
        cfg.setTitle("Crystal Heist");
        cfg.setWindowedMode(WINDOW_WIDTH, WINDOW_HEIGHT);
        cfg.setResizable(false);
        cfg.useVsync(true);
        new Lwjgl3Application(new MainView(config), cfg);
        Gdx.app.log(DesktopLauncher.class.getName(),
                "ventana lista (" + WINDOW_WIDTH + "x" + WINDOW_HEIGHT + "), config: " + config);
    }
}
