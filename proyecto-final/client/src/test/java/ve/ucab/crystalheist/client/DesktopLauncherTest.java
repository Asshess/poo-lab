package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

/**
 * La ventana debe quedar limitada a 60 FPS: sin vsync (Xvfb, GL por
 * software) el render sin tope quemaba ~360 % de CPU por cliente y subía
 * el CPU a 88 °C con tres clientes.
 */
class DesktopLauncherTest {

    private static Object campo(Object obj, String nombre) throws Exception {
        Class<?> c = obj.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(nombre);
                f.setAccessible(true);
                return f.get(obj);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(nombre);
    }

    @Test
    void laVentanaLimitaLosFpsAunqueNoHayaVsync() throws Exception {
        Lwjgl3ApplicationConfiguration cfg = DesktopLauncher.windowConfig();
        assertEquals(60, campo(cfg, "foregroundFPS"), "tope de FPS en primer plano");
        assertEquals(15, campo(cfg, "idleFPS"), "tope de FPS minimizada/sin foco");
        assertTrue((Boolean) campo(cfg, "vSyncEnabled"), "vsync pedido cuando exista");
        assertEquals(768, campo(cfg, "windowWidth"), "ancho de ventana");
        assertEquals(448, campo(cfg, "windowHeight"), "alto de ventana");
        assertEquals("Crystal Heist", campo(cfg, "title"));
    }
}
