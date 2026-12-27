package ve.ucab.crystalheist.client;

import java.util.List;
import ve.ucab.crystalheist.net.RoomInfo;
import ve.ucab.crystalheist.net.RoomState;
import ve.ucab.crystalheist.net.RoomVisibility;

/**
 * Estado y lógica del menú de salas (F3 fase 7, doc 15 §3), <b>sin
 * libGDX</b> para poder probarlo en JUnit (mismo patrón que {@link
 * ConnectForm}). Cuatro opciones navegables:
 *
 * <ul>
 *   <li>{@link Field#QUICK_PLAY}: partida rápida (el servidor ubica o crea
 *       una sala pública),</li>
 *   <li>{@link Field#CREATE_ROOM}: crear sala; {@code P} alterna entre
 *       {@link RoomVisibility#PUBLIC} y {@link RoomVisibility#PRIVATE},</li>
 *   <li>{@link Field#JOIN_ROOM}: unirse con un código de 4 letras (campo
 *       editable, mayúsculas, máximo 4),</li>
 *   <li>{@link Field#PUBLIC_LIST}: elegir una de las salas públicas listadas
 *       (las que están en partida se ven pero no se unen).</li>
 * </ul>
 *
 * <p>La lista de públicas llega del servidor ({@code RoomList}); la
 * sincroniza la vista con {@link #setPublicRooms(List)}. Las decisiones de
 * qué enviar al servidor las toma {@link NetSession}; aquí solo hay estado
 * de formulario.</p>
 */
public final class RoomMenuForm {

    /** Opciones navegables del menú, en orden. */
    public enum Field {
        /** Partida rápida. */
        QUICK_PLAY,
        /** Crear sala pública o privada. */
        CREATE_ROOM,
        /** Unirse con código de 4 letras. */
        JOIN_ROOM,
        /** Elegir de la lista de salas públicas. */
        PUBLIC_LIST
    }

    /** Longitud máxima del código de sala (4 letras, doc 15 §4). */
    public static final int CODE_LENGTH = 4;

    private Field field = Field.QUICK_PLAY;
    private RoomVisibility createVisibility = RoomVisibility.PUBLIC;
    private final StringBuilder codeInput = new StringBuilder();
    private List<RoomInfo> publicRooms = List.of();
    private int listCursor = 0;

    /** @return la opción seleccionada. */
    public Field field() {
        return field;
    }

    /**
     * Mueve la opción seleccionada (arriba/abajo/TAB), dando la vuelta.
     *
     * @param delta +1 o −1
     */
    public void moveField(int delta) {
        Field[] fields = Field.values();
        field = fields[Math.floorMod(field.ordinal() + delta, fields.length)];
    }

    /**
     * Selecciona una opción concreta (lo usan los tests).
     *
     * @param next opción a seleccionar
     */
    public void selectField(Field next) {
        this.field = next;
    }

    /** @return la visibilidad con la que se creará la sala. */
    public RoomVisibility createVisibility() {
        return createVisibility;
    }

    /** Alterna entre pública y privada (tecla {@code P} en CREATE_ROOM). */
    public void toggleCreateVisibility() {
        createVisibility = createVisibility == RoomVisibility.PUBLIC
                ? RoomVisibility.PRIVATE
                : RoomVisibility.PUBLIC;
    }

    /** @return el código escrito (puede estar vacío o ser parcial). */
    public String codeInput() {
        return codeInput.toString();
    }

    /**
     * Escribe un carácter en el código (solo letras y dígitos, en mayúscula,
     * hasta {@link #CODE_LENGTH}).
     *
     * @param c carácter tecleado
     * @return true si el carácter se aceptó
     */
    public boolean typeCodeChar(char c) {
        if (codeInput.length() >= CODE_LENGTH) {
            return false;
        }
        if (!Character.isLetterOrDigit(c)) {
            return false;
        }
        codeInput.append(Character.toUpperCase(c));
        return true;
    }

    /** Borra el último carácter del código. */
    public void backspaceCode() {
        if (codeInput.length() > 0) {
            codeInput.deleteCharAt(codeInput.length() - 1);
        }
    }

    /** Vacía el campo de código (al confirmar o salir). */
    public void clearCode() {
        codeInput.setLength(0);
    }

    /**
     * Sincroniza la lista de salas públicas recibida del servidor y ajusta el
     * cursor de la lista si se pasó del final.
     *
     * @param rooms salas públicas (nunca null; puede estar vacía)
     */
    public void setPublicRooms(List<RoomInfo> rooms) {
        publicRooms = List.copyOf(rooms);
        if (listCursor >= publicRooms.size()) {
            listCursor = publicRooms.isEmpty() ? 0 : publicRooms.size() - 1;
        }
    }

    /** @return la lista de salas públicas vigente (puede estar vacía). */
    public List<RoomInfo> publicRooms() {
        return publicRooms;
    }

    /**
     * Mueve el cursor dentro de la lista de públicas (da la vuelta).
     *
     * @param delta +1 o −1
     */
    public void moveListCursor(int delta) {
        if (publicRooms.isEmpty()) {
            listCursor = 0;
            return;
        }
        listCursor = Math.floorMod(listCursor + delta, publicRooms.size());
    }

    /** @return el índice del cursor de la lista (0 si no hay salas). */
    public int listCursor() {
        return listCursor;
    }

    /** @return la sala pública seleccionada en la lista, o {@code null}. */
    public RoomInfo selectedRoom() {
        if (publicRooms.isEmpty()) {
            return null;
        }
        return publicRooms.get(listCursor);
    }

    /**
     * @return true si la sala seleccionada de la lista admite un jugador
     *         nuevo ahora mismo (abierta y con puesto libre, doc 15 §2)
     */
    public boolean canJoinSelected() {
        RoomInfo room = selectedRoom();
        return room != null && room.state() == RoomState.OPEN && room.players() < room.maxPlayers();
    }

    /**
     * @return true si el campo de código tiene un código completo y se puede
     *         intentar unirse
     */
    public boolean canSubmitCode() {
        return codeInput.length() == CODE_LENGTH;
    }

    /**
     * @return una etiqueta legible de la opción actual (para la vista y los
     *         mensajes de ayuda)
     */
    public String fieldLabel() {
        return switch (field) {
            case QUICK_PLAY -> "Partida rápida";
            case CREATE_ROOM -> "Crear sala (" + visibilityLabel(createVisibility) + ")";
            case JOIN_ROOM -> "Unirse con código";
            case PUBLIC_LIST -> "Salas públicas";
        };
    }

    /**
     * @param visibility visibilidad de la sala
     * @return etiqueta corta (PÚBLICA / PRIVADA)
     */
    public static String visibilityLabel(RoomVisibility visibility) {
        return visibility == RoomVisibility.PUBLIC ? "PÚBLICA" : "PRIVADA";
    }
}