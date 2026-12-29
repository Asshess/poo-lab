package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests del perfil local (F4 M8, doc 16 §M8): los contadores solo suben
 * con {@link ProfileStore#recordMatch}, el nivel progresa con las
 * victorias (Ratero → Carterista → Atracador → Cerebro) y el archivo es
 * tolerante a la edición a mano (roto o ausente → ceros; nunca revienta
 * el cliente). Cada regla lleva su caso que la viola y el que la cumple.
 */
class ProfileStoreTest {

    /** Caso que cumple: recordMatch suma partida, victoria si ganó y
     *  cristales; cristales negativos no restan. */
    @Test
    void recordMatchSumaPartidasVictoriasYCristales() {
        ProfileStore p = new ProfileStore();
        p.recordMatch(true, 7);
        p.recordMatch(false, 3);
        p.recordMatch(true, -5); // cristales negativos no restan
        assertEquals(3, p.matches());
        assertEquals(2, p.wins());
        assertEquals(10, p.crystalsDeposited());
    }

    /** Caso que la viola: una derrota no resta victorias ni cristales —
     *  los contadores solo suben (un perfil que «pierde» stats rompería
     *  el nivel alcanzado). */
    @Test
    void losContadoresSoloSuben() {
        ProfileStore p = new ProfileStore();
        p.recordMatch(true, 10);
        int winsAntes = p.wins();
        int cristalesAntes = p.crystalsDeposited();
        p.recordMatch(false, 0);
        assertTrue(p.wins() >= winsAntes, "una derrota no resta victorias");
        assertTrue(p.crystalsDeposited() >= cristalesAntes,
                "una derrota no resta cristales");
        assertTrue(p.matches() > 1, "las partidas solo suben");
    }

    /** Caso que cumple: los niveles progresan con las victorias y el
     *  umbral es inclusivo (alcanzarlo ya promueve). */
    @Test
    void losNivelesProgisanConLasVictorias() {
        assertEquals("Ratero", ProfileStore.rankNameFor(0));
        assertEquals("Ratero", ProfileStore.rankNameFor(ProfileStore.WINS_CARTERISTA - 1));
        assertEquals("Carterista", ProfileStore.rankNameFor(ProfileStore.WINS_CARTERISTA));
        assertEquals("Atracador", ProfileStore.rankNameFor(ProfileStore.WINS_ATRACADOR));
        assertEquals("Cerebro", ProfileStore.rankNameFor(ProfileStore.WINS_CEREBRO));
        assertEquals("Cerebro", ProfileStore.rankNameFor(999));
    }

    /** Caso que la viola: victorias negativas (archivo editado a mano con
     *  un menos) no revientan rankNameFor: sigue siendo Ratero. */
    @Test
    void victoriasNegativasSiguenSiendoRatero() {
        assertEquals("Ratero", ProfileStore.rankNameFor(-1));
    }

    /** Caso que cumple: save escribe y load recupera el perfil (ida y
     *  vuelta por disco; save crea los directorios que faltan). */
    @Test
    void guardarYCargarConservaElPerfil(@TempDir Path tmp) throws IOException {
        Path file = tmp.resolve("sub/dir").resolve(ProfileStore.FILE_NAME);
        ProfileStore p = ProfileStore.load(file);
        p.recordMatch(true, 4);
        p.recordMatch(false, 2);
        p.save();
        assertTrue(Files.isRegularFile(file), "save crea los directorios que faltan");

        ProfileStore cargado = ProfileStore.load(file);
        assertEquals(2, cargado.matches());
        assertEquals(1, cargado.wins());
        assertEquals(6, cargado.crystalsDeposited());
        assertEquals("Ratero", cargado.rankName());
    }

    /** Caso que la viola: un perfil de memoria (sin archivo) guarda sin
     *  reventar — save() es no-op cuando no hay archivo. */
    @Test
    void elPerfilDeMemoriaGuardaSinArchivo() throws IOException {
        ProfileStore p = new ProfileStore();
        p.recordMatch(true, 1);
        p.save(); // no lanza: sin archivo no hay nada que escribir
        assertEquals(1, p.wins());
    }

    /** Caso que la viola: un archivo corrupto no revienta el cliente — el
     *  perfil arranca en ceros (tolerante a la edición a mano). */
    @Test
    void elArchivoRotoArrancaEnCeros(@TempDir Path tmp) throws IOException {
        Path file = tmp.resolve(ProfileStore.FILE_NAME);
        Files.writeString(file, "{ esto no es json [[[", StandardCharsets.UTF_8);
        ProfileStore p = ProfileStore.load(file);
        assertEquals(0, p.matches());
        assertEquals(0, p.wins());
        assertEquals(0, p.crystalsDeposited());
        assertEquals("Ratero", p.rankName());
    }

    /** Caso que la viola: un archivo ausente arranca en ceros (primer
     *  arranque del cliente). */
    @Test
    void elArchivoFaltanteArrancaEnCeros(@TempDir Path tmp) {
        ProfileStore p = ProfileStore.load(tmp.resolve("no-existe.json"));
        assertEquals(0, p.matches());
        assertEquals(0, p.wins());
        assertEquals(0, p.crystalsDeposited());
    }

    /** Caso que cumple: la edición a mano con espacios, orden libre y
     *  campos extra se respeta (el parser tolerante lee la clave donde
     *  esté). */
    @Test
    void laEdicionAManoConEspaciosYOrdenLibreSeRespeta(@TempDir Path tmp) throws IOException {
        Path file = tmp.resolve(ProfileStore.FILE_NAME);
        Files.writeString(file, """
                {
                  "crystalsDeposited": 42,
                  "wins": 7,
                  "matches": 9,
                  "nota": "editado a mano"
                }
                """, StandardCharsets.UTF_8);
        ProfileStore p = ProfileStore.load(file);
        assertEquals(9, p.matches());
        assertEquals(7, p.wins());
        assertEquals(42, p.crystalsDeposited());
        assertEquals("Carterista", p.rankName(), "7 victorias ≥ 5: Carterista");
    }

    /** Caso que la viola: valores negativos del archivo se reducen a 0 —
     *  un perfil con «wins: -1» no revienta ni cuenta hacia atrás. */
    @Test
    void losValoresNegativosDelArchivoSeClampeanACero(@TempDir Path tmp) throws IOException {
        Path file = tmp.resolve(ProfileStore.FILE_NAME);
        Files.writeString(file,
                "{\"matches\": -3, \"wins\": -1, \"crystalsDeposited\": -10}",
                StandardCharsets.UTF_8);
        ProfileStore p = ProfileStore.load(file);
        assertEquals(0, p.matches());
        assertEquals(0, p.wins());
        assertEquals(0, p.crystalsDeposited());
    }

    /** Caso que cumple: parseInt tolerante — clave ausente o valor no
     *  numérico dan 0; un número válido se lee con espacios alrededor. */
    @Test
    void parseIntToleranteASuClaveYValor() {
        assertEquals(0, ProfileStore.parseInt("{}", "matches"));
        assertEquals(0, ProfileStore.parseInt("{\"matches\": \"abc\"}", "matches"));
        assertEquals(5, ProfileStore.parseInt("{\"matches\": 5}", "matches"));
        assertEquals(5, ProfileStore.parseInt("{\"matches\"  :  5}", "matches"));
        assertEquals(-2, ProfileStore.parseInt("{\"wins\": -2}", "wins"));
    }
}