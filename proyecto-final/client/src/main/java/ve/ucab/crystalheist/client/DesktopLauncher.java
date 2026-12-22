package ve.ucab.crystalheist.client;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;

/**
 * Arranque de escritorio: ventana de F1 (seleccion de clase + partida en
 * {@code vault01}, ver {@link GameView}).
 *
 * <pre>java -jar client/target/client.jar --host localhost --port 5555 --name Ana</pre>
 *
 * <p>En F1 los argumentos de red se aceptan pero no se usan (modo solo);
 * el {@code --name} es el nombre que aparece sobre el heroe.</p>
 */
public final class DesktopLauncher {

    /** Resolución de la ventana; coincide con las capturas del moodboard (D5). */
    static final int WINDOW_WIDTH = 768;
    static final int WINDOW_HEIGHT = 448;

    private DesktopLauncher() {
    }

    public static void main(String[] args) {
        LauncherConfig config = LauncherConfig.parse(args);
        Lwjgl3ApplicationConfiguration cfg = new Lwjgl3ApplicationConfiguration();
        cfg.setTitle("Crystal Heist");
        cfg.setWindowedMode(WINDOW_WIDTH, WINDOW_HEIGHT);
        cfg.setResizable(false);
        cfg.useVsync(true);
        new Lwjgl3Application(new GameView(config), cfg);
        Gdx.app.log(DesktopLauncher.class.getName(),
                "ventana lista (" + WINDOW_WIDTH + "x" + WINDOW_HEIGHT + "), config: " + config);
    }
}
