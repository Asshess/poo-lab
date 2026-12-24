package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests del {@link LauncherConfig}: defaults de fábrica, defaults desde
 * {@code client.properties} y anulación por argumentos de línea de
 * comandos (la jerarquía es: fábrica < archivo < argumentos).
 */
class LauncherConfigTest {

    @Test
    void sinArgumentosYSinArchivoSonLosDefaults() {
        LauncherConfig config = LauncherConfig.parse(new String[0]);
        assertEquals("localhost", config.host());
        assertEquals(5555, config.port());
        assertEquals("Jugador", config.name());
        assertEquals("menu", config.mode());
        assertEquals("", config.key());
        assertFalse(config.isOnline());
        assertFalse(config.isSolo());
    }

    @Test
    void losArgumentosAnulanLosDefaults() {
        LauncherConfig config = LauncherConfig.parse(new String[] {
            "--host", "10.9.0.1", "--port", "5600",
            "--name", "Ana", "--mode", "online", "--key", "abc",
        });
        assertEquals("10.9.0.1", config.host());
        assertEquals(5600, config.port());
        assertEquals("Ana", config.name());
        assertEquals("online", config.mode());
        assertEquals("abc", config.key());
        assertTrue(config.isOnline());
    }

    @Test
    void elArchivoDePropiedadesFijaLosDefaults() {
        Properties props = new Properties();
        props.setProperty("host", "vps.ejemplo");
        props.setProperty("port", "5555");
        props.setProperty("name", "Luis");
        props.setProperty("mode", "online");
        props.setProperty("key", "1234");
        LauncherConfig config = LauncherConfig.parse(props, new String[0]);
        assertEquals("vps.ejemplo", config.host());
        assertEquals("Luis", config.name());
        assertTrue(config.isOnline());
        assertEquals("1234", config.key());
    }

    @Test
    void losArgumentosTienenPreferenciaSobreElArchivo() {
        Properties props = new Properties();
        props.setProperty("host", "vps.ejemplo");
        props.setProperty("mode", "online");
        LauncherConfig config = LauncherConfig.parse(props, new String[] {"--host", "127.0.0.1"});
        assertEquals("127.0.0.1", config.host(), "el argumento gana al archivo");
        assertEquals("online", config.mode(), "lo que el argumento no toca viene del archivo");
    }

    @Test
    void unPuertoIlegibleEnElArchivoCaeAlDefault() {
        Properties props = new Properties();
        props.setProperty("port", "no-es-un-numero");
        LauncherConfig config = LauncherConfig.parse(props, new String[0]);
        assertEquals(5555, config.port());
    }

    @Test
    void losArgumentosDesconocidosSeIgnoran() {
        LauncherConfig config = LauncherConfig.parse(new String[] {"--foo", "bar"});
        assertEquals("localhost", config.host());
    }

    @Test
    void loadLeeElArchivoDelDirectorioYLoAnulaConArgs(@TempDir Path tmp) throws IOException {
        Path file = tmp.resolve("client.properties");
        Files.writeString(file, "host=vps.ejemplo\nname=Sofi\nmode=online\n");
        LauncherConfig config = LauncherConfig.load(file, new String[] {"--name", "Ana"});
        assertEquals("vps.ejemplo", config.host());
        assertEquals("Ana", config.name(), "el argumento anula al archivo");
        assertEquals("online", config.mode());
    }

    @Test
    void loadSinArchivoUsaLosDefaults(@TempDir Path tmp) {
        LauncherConfig config = LauncherConfig.load(tmp.resolve("inexistente.properties"),
                new String[] {"--mode", "solo"});
        assertEquals("localhost", config.host());
        assertEquals("solo", config.mode());
        assertTrue(config.isSolo());
    }
}
