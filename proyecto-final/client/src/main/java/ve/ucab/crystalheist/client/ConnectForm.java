package ve.ucab.crystalheist.client;

import java.util.ArrayList;
import java.util.List;
import ve.ucab.crystalheist.net.ConnectionTarget;

/**
 * Estado y lógica del menú de conexión Online/LAN ({@code docs/PROMPT-F2.md},
 * tareas 2.13 y 2.14), sin libGDX para poder probarlo en JUnit:
 *
 * <ul>
 *   <li>destino: {@link ConnectionTarget.Mode#PUBLIC} (valores de
 *       {@code client.properties}), {@link ConnectionTarget.Mode#LOCAL}
 *       ({@code localhost}) o {@link ConnectionTarget.Mode#OTHER} (IP u
 *       host escrito a mano),</li>
 *   <li>campos editables: host (solo en OTRO), puerto y clave,</li>
 *   <li>validación y conversión a {@link ConnectionTarget} +
 *       {@link LauncherConfig}.</li>
 * </ul>
 */
public final class ConnectForm {

    /** Campos navegables del menú. */
    public enum Field {
        /** Selector de destino (público / local / otro). */
        TARGET,
        /** Host o IP (editable solo en modo OTRO). */
        HOST,
        /** Puerto TCP (1-65535). */
        PORT,
        /** Clave del servidor (opcional). */
        KEY,
        /** Botón CONECTAR. */
        CONNECT,
        /** Botón BUSCAR LAN (descubrimiento UDP, doc 13 §4.4). */
        LAN_SCAN
    }

    private static final int MAX_PORT_DIGITS = 5;
    private static final int MAX_HOST_LENGTH = 64;
    private static final int MAX_KEY_LENGTH = 64;

    private final String publicHost;
    private final String defaultKey;
    private ConnectionTarget.Mode mode;
    private Field field = Field.TARGET;
    private String hostInput;
    private String portInput;
    private String keyInput;

    /**
     * @param base configuración de arranque (sus valores de host, puerto y
     *             clave son los del servidor público)
     */
    public ConnectForm(LauncherConfig base) {
        if (base == null) {
            throw new NullPointerException("base no puede ser null");
        }
        this.publicHost = base.host();
        this.defaultKey = base.key();
        this.hostInput = base.host();
        this.portInput = String.valueOf(base.port());
        this.keyInput = base.key();
        this.mode = ConnectionTarget.Mode.PUBLIC;
    }

    /** @return el destino elegido. */
    public ConnectionTarget.Mode mode() {
        return mode;
    }

    /** @return el campo seleccionado. */
    public Field field() {
        return field;
    }

    /** @return el host del servidor público (de {@code client.properties}). */
    public String publicHost() {
        return publicHost;
    }

    /** @return el host editable del modo OTRO. */
    public String hostInput() {
        return hostInput;
    }

    /** @return el texto del campo de puerto. */
    public String portInput() {
        return portInput;
    }

    /** @return el texto del campo de clave. */
    public String keyInput() {
        return keyInput;
    }

    /** @return el host al que se conectará con el modo actual. */
    public String effectiveHost() {
        return switch (mode) {
            case PUBLIC -> publicHost;
            case LOCAL -> ConnectionTarget.LOCAL_HOST;
            case OTHER -> hostInput;
        };
    }

    /** @return el puerto como número, o −1 si el campo no es un número válido. */
    public int effectivePort() {
        try {
            return Integer.parseInt(portInput.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** @return la clave que se enviará en el {@code Hello}. */
    public String effectiveKey() {
        return keyInput;
    }

    /** @return los campos visibles en el modo actual, en orden de navegación. */
    public List<Field> visibleFields() {
        List<Field> fields = new ArrayList<>();
        fields.add(Field.TARGET);
        if (mode == ConnectionTarget.Mode.OTHER) {
            fields.add(Field.HOST);
        }
        fields.add(Field.PORT);
        fields.add(Field.KEY);
        fields.add(Field.CONNECT);
        fields.add(Field.LAN_SCAN);
        return fields;
    }

    /**
     * Cambia el destino (A/D o flechas en el selector).
     *
     * @param delta +1 o −1 (se da la vuelta)
     */
    public void cycleMode(int delta) {
        ConnectionTarget.Mode[] modes = ConnectionTarget.Mode.values();
        mode = modes[Math.floorMod(mode.ordinal() + delta, modes.length)];
        if (mode != ConnectionTarget.Mode.OTHER && field == Field.HOST) {
            field = Field.TARGET;
        }
    }

    /**
     * Mueve el campo seleccionado (arriba/abajo/TAB), saltando el host
     * cuando el modo no es OTRO.
     *
     * @param delta +1 o −1 (se da la vuelta)
     */
    public void moveField(int delta) {
        List<Field> fields = visibleFields();
        int index = fields.indexOf(field);
        if (index < 0) {
            index = 0;
        }
        field = fields.get(Math.floorMod(index + delta, fields.size()));
    }

    /**
     * Selecciona un campo concreto (los tests lo usan para escribir).
     *
     * @param next campo visible del modo actual
     * @throws IllegalArgumentException si el campo no es visible ahora
     */
    public void selectField(Field next) {
        if (!visibleFields().contains(next)) {
            throw new IllegalArgumentException("campo no visible: " + next);
        }
        this.field = next;
    }

    /**
     * Escribe un carácter imprimible en el campo activo (si acepta texto).
     *
     * @param c carácter tecleado
     */
    public void typeChar(char c) {
        if (c < 32 || c > 126) {
            return;
        }
        switch (field) {
            case HOST -> {
                if (mode == ConnectionTarget.Mode.OTHER
                        && isHostChar(c) && hostInput.length() < MAX_HOST_LENGTH) {
                    hostInput += c;
                }
            }
            case PORT -> {
                if (Character.isDigit(c) && portInput.length() < MAX_PORT_DIGITS) {
                    portInput += c;
                }
            }
            case KEY -> {
                if (keyInput.length() < MAX_KEY_LENGTH) {
                    keyInput += c;
                }
            }
            default -> {
                // TARGET y CONNECT no aceptan texto
            }
        }
    }

    /** Borra el último carácter del campo activo (si acepta texto). */
    public void backspace() {
        switch (field) {
            case HOST -> {
                if (mode == ConnectionTarget.Mode.OTHER && !hostInput.isEmpty()) {
                    hostInput = hostInput.substring(0, hostInput.length() - 1);
                }
            }
            case PORT -> {
                if (!portInput.isEmpty()) {
                    portInput = portInput.substring(0, portInput.length() - 1);
                }
            }
            case KEY -> {
                if (!keyInput.isEmpty()) {
                    keyInput = keyInput.substring(0, keyInput.length() - 1);
                }
            }
            default -> {
                // nada que borrar
            }
        }
    }

    /**
     * Valida el formulario antes de conectar.
     *
     * @return el mensaje de error para la pantalla, o {@code null} si es válido
     */
    public String validationError() {
        String host = effectiveHost();
        if (host == null || host.isBlank()) {
            return "Falta la IP o el nombre del servidor";
        }
        if (host.chars().anyMatch(Character::isWhitespace)) {
            return "El servidor no puede tener espacios";
        }
        int port = effectivePort();
        if (port < 1 || port > 65535) {
            return "Puerto inválido (1-65535)";
        }
        return null;
    }

    /**
     * Construye el destino de red con el modo, host y puerto actuales.
     *
     * @return el destino
     * @throws IllegalStateException si el formulario no es válido
     */
    public ConnectionTarget target() {
        if (validationError() != null) {
            throw new IllegalStateException(validationError());
        }
        int port = effectivePort();
        return switch (mode) {
            case PUBLIC -> ConnectionTarget.publicServer(publicHost, port);
            case LOCAL -> ConnectionTarget.local(port);
            case OTHER -> ConnectionTarget.other(hostInput, port);
        };
    }

    /**
     * Convierte el formulario en la configuración que consume
     * {@link OnlineView} (conserva nombre, modo y lag del arranque).
     *
     * @param base configuración de arranque
     * @return la configuración con host, puerto y clave del formulario
     * @throws IllegalStateException si el formulario no es válido
     */
    public LauncherConfig toConfig(LauncherConfig base) {
        String error = validationError();
        if (error != null) {
            throw new IllegalStateException(error);
        }
        return base.withConnection(effectiveHost(), effectivePort(), effectiveKey());
    }

    /**
     * Rellena el formulario con una partida descubierta en la LAN (F4 fase 4,
     * doc 13 §4.4): cambia al modo OTRO y copia la IP y el puerto TCP de la
     * oferta. La IP se copia tal cual (sin filtrar por {@code typeChar}) porque
     * viene de {@link ServerOffer}, ya validada; así funcionan también las
     * direcciones IPv6. El resto de campos (clave) se conservan.
     *
     * @param offer partida descubierta
     * @throws NullPointerException si la oferta es {@code null}
     */
    public void applyOffer(ServerOffer offer) {
        if (offer == null) {
            throw new NullPointerException("offer no puede ser null");
        }
        mode = ConnectionTarget.Mode.OTHER;
        hostInput = offer.address().getHostAddress();
        portInput = String.valueOf(offer.tcpPort());
        if (field == Field.HOST) {
            field = Field.TARGET;
        }
    }

    /**
     * Etiqueta legible de una oferta para la lista de resultados: nombre del
     * anfitrión, {@code IP:puerto} y jugadores ({@code actuales/máx}). Pura,
     * para probar sin red.
     *
     * @param offer partida descubierta
     * @return texto para mostrar (p. ej. {@code "Ana  192.168.1.5:5555  (1/3)"})
     */
    public static String offerLabel(ServerOffer offer) {
        if (offer == null) {
            return "";
        }
        return offer.hostName() + "  " + offer.address().getHostAddress() + ":"
                + offer.tcpPort() + "  (" + offer.players() + "/" + offer.maxPlayers() + ")";
    }

    /**
     * @return la clave por defecto de {@code client.properties} (para mostrar)
     */
    String defaultKey() {
        return defaultKey;
    }

    /**
     * @param mode destino
     * @return etiqueta corta para el selector del menú
     */
    static String modeLabel(ConnectionTarget.Mode mode) {
        return switch (mode) {
            case PUBLIC -> "PÚBLICO";
            case LOCAL -> "LOCAL";
            case OTHER -> "OTRO (IP)";
        };
    }

    private static boolean isHostChar(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                || (c >= '0' && c <= '9') || c == '.' || c == '-';
    }
}
