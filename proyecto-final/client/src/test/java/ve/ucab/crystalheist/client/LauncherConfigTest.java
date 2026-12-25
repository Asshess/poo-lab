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
        assertEquals(0L, config.lagMillis());
        assertFalse(config.hasSimulatedLag());
        assertFalse(config.isOnline());
        assertFalse(config.isSolo());
        assertFalse(config.isHost());
    }

    @Test
    void elFlagLagActivaLaLatenciaSimulada() {
        LauncherConfig config = LauncherConfig.parse(new String[] {"--lag", "200"});
        assertEquals(200L, config.lagMillis());
        assertTrue(config.hasSimulatedLag());
        // un lag negativo se trata como 0
        assertEquals(0L, LauncherConfig.parse(new String[] {"--lag", "-50"}).lagMillis());
    }

    @Test
    void elModoHostSeReconoce() {
        LauncherConfig config = LauncherConfig.parse(new String[] {"--mode", "host"});
        assertTrue(config.isHost());
        assertFalse(config.isOnline());
        assertFalse(config.isSolo());
    }

    @Test
    void seAceptanLosAliasDeclientPropertiesDelPlan13() {
        Properties props = new Properties();
        props.setProperty("online.host", "vps.crystalheist.test");
        props.setProperty("online.port", "5600");
        props.setProperty("online.serverPassword", "clave13");
        props.setProperty("player.name", "Sofi");
        props.setProperty("lan.port", "5557");
        props.setProperty("lag", "150");
        LauncherConfig config = LauncherConfig.parse(props, new String[0]);
        assertEquals("vps.crystalheist.test", config.host());
        assertEquals(5600, config.port());
        assertEquals("clave13", config.key());
        assertEquals("Sofi", config.name());
        assertEquals(150L, config.lagMillis());
    }

    @Test
    void withConnectionConservaNombreModoYlag() {
        LauncherConfig base = LauncherConfig.parse(new String[] {
            "--host", "vps.crystalheist.test", "--port", "5555", "--name", "Ana",
            "--mode", "host", "--key", "vieja", "--lag", "200",
        });
        LauncherConfig local = base.withConnection("localhost", 5600, "");
        assertEquals("localhost", local.host());
        assertEquals(5600, local.port());
        assertEquals("", local.key());
        assertEquals("Ana", local.name());
        assertEquals("host", local.mode());
        assertEquals(200L, local.lagMillis());
    }

    @Test
    void losArgumentosAnulanLosDefaults() {
        LauncherConfig config = LauncherConfig.parse(new String[] {
            "--host", "203.0.113.10", "--port", "5600",
            "--name", "Ana", "--mode", "online", "--key", "abc",
        });
        assertEquals("203.0.113.10", config.host());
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
