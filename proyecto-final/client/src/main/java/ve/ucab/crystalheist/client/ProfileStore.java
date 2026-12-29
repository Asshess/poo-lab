package ve.ucab.crystalheist.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

/**
 * Perfil local del jugador (F4 M8, doc 16 §M8): partidas, victorias y
 * cristales depositados, más un nivel con nombre — Ratero → Carterista →
 * Atracador → Cerebro— que progresa con las victorias. Se guarda en {@value
 * #FILE_NAME} del directorio de trabajo (mismo patrón que {@code
 * AudioMixer}): JSON plano, <b>local y editable a mano</b>; no hay cuentas
 * ni servidor de perfiles (doc 16 §8: «qué no se hace, a propósito»).
 *
 * <p>Tolerante a mano: si el archivo falta o está roto, el perfil arranca
 * en ceros (nunca revienta el cliente por editar un número). Los contadores
 * solo suben con {@link #recordMatch}; la edición a mano es para el gusto
 * de jugar (doc 16 §M8).</p>
 *
 * <p>El umbral de cada nivel lo fija {@code docs/decisiones.md} (el doc 16
 * no fija números: es cosmetología local).</p>
 */
public final class ProfileStore {

    /** Nombre del archivo del perfil (directorio de trabajo). */
    public static final String FILE_NAME = "profile.json";

    /** Victorias necesarias para ser Carterista (nivel 2). */
    public static final int WINS_CARTERISTA = 5;
    /** Victorias necesarias para ser Atracador (nivel 3). */
    public static final int WINS_ATRACADOR = 15;
    /** Victorias necesarias para ser Cerebro (nivel 4). */
    public static final int WINS_CEREBRO = 30;

    private static final Logger LOG = Logger.getLogger(ProfileStore.class.getName());

    private int matches;
    private int wins;
    private int crystalsDeposited;
    /** Archivo donde se persiste; {@code null} = solo memoria (tests). */
    private Path file;

    /** Perfil en memoria (sin archivo): lo usan los tests. */
    public ProfileStore() {
    }

    /**
     * Carga el perfil desde {@code file}; si falta o está roto, arranca en
     * ceros (el archivo se sobrescribe al primer {@link #save()}).
     *
     * @param file archivo del perfil ({@code null} = solo memoria)
     * @return el perfil cargado
     */
    public static ProfileStore load(Path file) {
        ProfileStore profile = new ProfileStore();
        profile.file = file;
        if (file != null && Files.isRegularFile(file)) {
            try {
                String json = Files.readString(file, StandardCharsets.UTF_8);
                profile.matches = clamp(parseInt(json, "matches"));
                profile.wins = clamp(parseInt(json, "wins"));
                profile.crystalsDeposited = clamp(parseInt(json, "crystalsDeposited"));
            } catch (IOException | RuntimeException e) {
                LOG.warning("profile.json ilegible, arrancando en ceros: " + e);
                profile.matches = 0;
                profile.wins = 0;
                profile.crystalsDeposited = 0;
            }
        }
        return profile;
    }

    /**
     * Registra una partida terminada (F4 M8): suma una partida, una victoria
     * si {@code won} y los cristales depositados por el jugador local.
     *
     * @param won si el jugador local ganó la partida
     * @param crystals cristales depositados por el jugador local
     */
    public void recordMatch(boolean won, int crystals) {
        matches++;
        if (won) {
            wins++;
        }
        crystalsDeposited += Math.max(0, crystals);
    }

    /**
     * Guarda el perfil en su archivo (crea el directorio si falta). Sin
     * archivo (perfil de memoria) no hace nada.
     *
     * @throws IOException si el disco falla (quien llama lo registra: el
     *         cliente sigue jugando sin persistencia)
     */
    public void save() throws IOException {
        if (file == null) {
            return; // solo memoria (tests)
        }
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        String json = "{\n"
                + "  \"matches\": " + matches + ",\n"
                + "  \"wins\": " + wins + ",\n"
                + "  \"crystalsDeposited\": " + crystalsDeposited + "\n"
                + "}\n";
        Files.writeString(file, json, StandardCharsets.UTF_8);
    }

    /** @return partidas jugadas registradas. */
    public int matches() {
        return matches;
    }

    /** @return victorias registradas. */
    public int wins() {
        return wins;
    }

    /** @return cristales depositados acumulados. */
    public int crystalsDeposited() {
        return crystalsDeposited;
    }

    /** @return nombre del nivel actual según las victorias. */
    public String rankName() {
        return rankNameFor(wins);
    }

    /**
     * Nivel con nombre por victorias (doc 16 §M8: Ratero → Carterista →
     * Atracador → Cerebro). Umbrales en {@code docs/decisiones.md}.
     *
     * @param wins victorias acumuladas
     * @return el nombre del nivel
     */
    public static String rankNameFor(int wins) {
        if (wins >= WINS_CEREBRO) {
            return "Cerebro";
        }
        if (wins >= WINS_ATRACADOR) {
            return "Atracador";
        }
        if (wins >= WINS_CARTERISTA) {
            return "Carterista";
        }
        return "Ratero";
    }

    private static int clamp(int value) {
        return Math.max(0, value);
    }

    /**
     * Entero del campo {@code "key"} de un JSON plano tolerante: busca la
     * clave, el dos puntos y el siguiente número (acepta espacios y orden
     * libre; es para un archivo que un humano puede editar a mano).
     *
     * @return el valor, o 0 si la clave falta o no es un número
     */
    static int parseInt(String json, String key) {
        int quote = json.indexOf('"' + key + '"');
        if (quote < 0) {
            return 0;
        }
        int colon = json.indexOf(':', quote + key.length() + 2);
        if (colon < 0) {
            return 0;
        }
        int i = colon + 1;
        while (i < json.length() && json.charAt(i) != '-'
                && !Character.isDigit(json.charAt(i))) {
            i++;
        }
        int start = i;
        if (i < json.length() && json.charAt(i) == '-') {
            i++;
        }
        while (i < json.length() && Character.isDigit(json.charAt(i))) {
            i++;
        }
        if (start == i || (start == i - 1 && json.charAt(start) == '-')) {
            return 0;
        }
        try {
            return Integer.parseInt(json.substring(start, i));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}