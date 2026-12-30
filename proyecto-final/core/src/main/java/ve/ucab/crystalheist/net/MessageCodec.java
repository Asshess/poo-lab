package ve.ucab.crystalheist.net;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.UTFDataFormatException;
import java.util.ArrayList;
import java.util.List;
import ve.ucab.crystalheist.ability.AbilityType;
import ve.ucab.crystalheist.guard.GuardStateType;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.item.Bonus;
import ve.ucab.crystalheist.model.Direction;
import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.Mutator;

/**
 * Codificación del protocolo binario (doc 04 §4): cada mensaje viaja como
 * {@code [int longitud][byte tipo][payload]}, donde la longitud es el número
 * de bytes que siguen (el byte de tipo más el payload).
 *
 * <p>Se usa {@link DataOutputStream}/{@link DataInputStream} (prohibido
 * {@link java.io.ObjectOutputStream}); el tope por mensaje es
 * {@link Protocol#MAX_MESSAGE_BYTES}. Un tipo desconocido, una longitud
 * inválida o un payload truncado lanzan {@link ProtocolException}.</p>
 */
public final class MessageCodec {

    /** Código de enum ausente (clase u opción no elegida). */
    private static final int ENUM_ABSENT = 0xFF;

    private MessageCodec() {
    }

    /**
     * Escribe un mensaje con su prefijo de longitud.
     *
     * @param message mensaje a enviar
     * @param out flujo de salida del socket
     * @throws IOException si falla el transporte
     * @throws ProtocolException si el cuerpo excede 64 KB
     */
    public static void write(Message message, DataOutputStream out)
            throws IOException, ProtocolException {
        byte[] body = encodeBody(message);
        if (body.length > Protocol.MAX_MESSAGE_BYTES) {
            throw new ProtocolException("mensaje de " + body.length + " bytes excede el límite de "
                    + Protocol.MAX_MESSAGE_BYTES);
        }
        out.writeInt(body.length);
        out.write(body);
    }

    /**
     * Lee un mensaje completo del flujo.
     *
     * @param in flujo de entrada del socket
     * @return el mensaje, o {@code null} si el flujo terminó ordenadamente
     *         antes del prefijo (desconexión limpia)
     * @throws IOException si falla el transporte
     * @throws ProtocolException si la longitud es inválida, el tipo es
     *                           desconocido o el payload está truncado
     */
    public static Message read(DataInputStream in) throws IOException, ProtocolException {
        int length;
        try {
            length = in.readInt();
        } catch (EOFException e) {
            return null;
        }
        if (length == 0) {
            throw new ProtocolException("cuerpo de mensaje vacío (longitud 0)");
        }
        if (length < 0 || length > Protocol.MAX_MESSAGE_BYTES) {
            throw new ProtocolException("longitud inválida: " + length);
        }
        byte[] body = new byte[length];
        try {
            in.readFully(body);
        } catch (EOFException e) {
            throw new ProtocolException("frame truncado: se esperaban " + length + " bytes", e);
        }
        return decodeBody(body);
    }

    // ------------------------------------------------------------------
    // Codificación
    // ------------------------------------------------------------------

    private static byte[] encodeBody(Message message) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(64);
        DataOutputStream d = new DataOutputStream(bos);
        d.writeByte(message.type().ordinal());
        switch (message) {
            case Hello h -> {
                d.writeInt(h.protocolVersion());
                d.writeUTF(h.name());
                d.writeUTF(h.serverPassword());
            }
            case HelloAccepted h -> {
                d.writeInt(h.yourId());
                // F4 fase 5 (V6): el servidor avisa si arrancó con --dev
                // (doc 16 §2) para que el anfitrión vea el panel de
                // interruptores en el lobby.
                d.writeBoolean(h.devMode());
            }
            case RoomJoined r -> {
                d.writeUTF(r.code());
                d.writeInt(r.hostId());
                d.writeByte(r.slot());
            }
            case RoomUpdate r -> writeRoomUpdate(r, d);
            case ChooseClass c -> d.writeByte(c.heroClass().ordinal());
            case ReadyToggle r -> d.writeBoolean(r.ready());
            case ConfigureMatch c -> {
                d.writeByte(c.mapStyle().ordinal());
                d.writeByte(c.mode().ordinal());
            }
            case MatchStart m -> writeMatchStart(m, d);
            case MoveIntent m -> {
                d.writeInt(m.mask());
                d.writeInt(m.sequence());
            }
            case ShootIntent s -> d.writeByte(s.direction().ordinal());
            case AbilityIntent a ->
                    d.writeByte(a.direction() == null ? ENUM_ABSENT : a.direction().ordinal());
            case Snapshot s -> writeSnapshot(s, d);
            case GameEventMsg e -> writeGameEvent(e, d);
            case MatchEnd m -> writeMatchEnd(m, d);
            case Ping p -> d.writeLong(p.timestamp());
            case Pong p -> d.writeLong(p.timestamp());
            case Leave l -> {
                // sin payload
            }
            case ErrorMsg e -> d.writeByte(e.code().ordinal());
            // F3 fase 7: salas múltiples.
            case QuickPlay q -> {
                // sin payload
            }
            case CreateRoom c -> d.writeByte(c.visibility().ordinal());
            case JoinRoom j -> d.writeUTF(j.code());
            case ListRooms l -> {
                // sin payload
            }
            case Rematch r -> {
                // sin payload
            }
            case RoomList l -> writeRoomList(l, d);
            // F4 fase 5 (V6, apéndice): opciones de la partida.
            case SetMatchOptions s -> {
                d.writeShort(s.features().mask());
                d.writeByte(s.mutator().ordinal());
            }
            // F4 fase 8 (V8, apéndice): esquiva — sin payload (el servidor
            // resuelve dirección y valida cooldown/peso/clase).
            case DashIntent ignored -> {
                // sin payload
            }
        }
        return bos.toByteArray();
    }

    private static void writeRoomUpdate(RoomUpdate m, DataOutputStream d) throws IOException {
        d.writeUTF(m.code());
        d.writeByte(m.players().size());
        for (RoomUpdate.RoomPlayer p : m.players()) {
            d.writeInt(p.id());
            d.writeUTF(p.name());
            d.writeByte(p.slot());
            d.writeByte(p.heroClass() == null ? ENUM_ABSENT : p.heroClass().ordinal());
            d.writeBoolean(p.ready());
            d.writeBoolean(p.isHost());
        }
        d.writeByte(m.mapStyle().ordinal());
        d.writeByte(m.mode().ordinal());
        d.writeByte(m.state().ordinal());
        d.writeLong(m.seed());
        // F3 fase 7 (apéndice): visibilidad de la sala.
        d.writeByte(m.visibility().ordinal());
        // F4 fase 5 (V6, apéndice): opciones elegidas en el lobby.
        d.writeByte(m.mutator().ordinal());
        d.writeShort(m.features().mask());
    }

    /** Escribe la lista de salas públicas (F3 fase 7): tamaño + cada fila. */
    private static void writeRoomList(RoomList m, DataOutputStream d) throws IOException {
        // El tope lo pone maxRooms del servidor (pequeño), pero el record
        // puede viajar en tests: el tamaño va en int para no truncarlo.
        d.writeInt(m.rooms().size());
        for (RoomInfo info : m.rooms()) {
            d.writeUTF(info.code());
            d.writeInt(info.players());
            d.writeInt(info.maxPlayers());
            d.writeByte(info.mapStyle().ordinal());
            d.writeByte(info.state().ordinal());
        }
    }

    private static void writeMatchStart(MatchStart m, DataOutputStream d) throws IOException {
        d.writeLong(m.seed());
        d.writeByte(m.mapStyle().ordinal());
        d.writeByte(m.cols());
        d.writeByte(m.rows());
        d.write(m.grid());
        writeCell(m.core(), d);
        d.writeByte(m.spawns().size());
        for (MatchStart.Cell c : m.spawns()) {
            writeCell(c, d);
        }
        d.writeByte(m.zonas().size());
        for (List<MatchStart.Cell> zona : m.zonas()) {
            d.writeShort(zona.size());
            for (MatchStart.Cell c : zona) {
                writeCell(c, d);
            }
        }
        d.writeInt(m.hostId());
        // F4 fase 5 (V6, apéndice): las opciones con las que se juega.
        d.writeShort(m.features().mask());
        d.writeByte(m.mutator().ordinal());
    }

    private static void writeCell(MatchStart.Cell c, DataOutputStream d) throws IOException {
        d.writeShort(c.col());
        d.writeShort(c.row());
    }

    private static void writeSnapshot(Snapshot s, DataOutputStream d) throws IOException {
        d.writeLong(s.tick());
        d.writeByte(s.heroes().size());
        for (Snapshot.SnapshotHero h : s.heroes()) {
            d.writeInt(h.id());
            d.writeShort(h.xTenths());
            d.writeShort(h.yTenths());
            d.writeShort(h.hp());
            d.writeBoolean(h.alive());
            d.writeByte(h.state().ordinal());
            d.writeByte(h.heroClass().ordinal());
            d.writeInt(h.carried());
            d.writeInt(h.deposited());
            d.writeInt(h.respawnTicks());
            // Fase 4: efectos de bonus activos (RF-19/20).
            d.writeBoolean(h.camouflaged());
            d.writeShort(h.boosterTicks());
            d.writeShort(h.superchargeTicks());
        }
        d.writeByte(s.projectiles().size());
        for (Snapshot.SnapshotProjectile p : s.projectiles()) {
            d.writeInt(p.id());
            d.writeShort(p.xTenths());
            d.writeShort(p.yTenths());
            d.writeByte(p.direction().ordinal());
        }
        d.writeByte(s.crystals().size());
        for (Snapshot.SnapshotCrystal c : s.crystals()) {
            d.writeInt(c.id());
            d.writeShort(c.xTenths());
            d.writeShort(c.yTenths());
            d.writeInt(c.carrierId());
            // V7 (F4 M5): el kind del cristal viaja tras el portador.
            d.writeInt(c.kind());
        }
        d.writeByte(s.guards().size());
        for (Snapshot.SnapshotGuard g : s.guards()) {
            d.writeInt(g.id());
            d.writeShort(g.xTenths());
            d.writeShort(g.yTenths());
            d.writeShort(g.hp());
            d.writeByte(g.state().ordinal());
            d.writeShort(g.facingXTenths());
            d.writeShort(g.facingYTenths());
            // V9 (F4 M7): variante del guardia (0 = común, 1 = sabueso).
            d.writeByte(g.kind());
        }
        d.writeByte(s.traps().size());
        for (Snapshot.SnapshotTrap t : s.traps()) {
            d.writeInt(t.id());
            d.writeShort(t.col());
            d.writeShort(t.row());
        }
        // Fase 4: bonus sueltos (RF-18). El tipo viaja como byte unsigned.
        d.writeByte(s.bonuses().size());
        for (Snapshot.SnapshotBonus b : s.bonuses()) {
            d.writeInt(b.id());
            d.writeShort(b.xTenths());
            d.writeShort(b.yTenths());
            d.writeByte(b.typeCode());
        }
        // V9 (F4 M7, doc 16 §M7): cámaras de seguridad con el ángulo actual
        // de su cono (décimas de grado).
        d.writeByte(s.cameras().size());
        for (Snapshot.SnapshotCamera c : s.cameras()) {
            d.writeInt(c.id());
            d.writeShort(c.xTenths());
            d.writeShort(c.yTenths());
            d.writeShort(c.angleTenths());
        }
    }

    private static void writeGameEvent(GameEventMsg e, DataOutputStream d) throws IOException {
        d.writeByte(e.kind().ordinal());
        switch (e.kind()) {
            case HERO_DAMAGED -> {
                d.writeInt(e.heroId());
                d.writeInt(e.damage());
            }
            case ABILITY_USED -> {
                d.writeInt(e.heroId());
                d.writeByte(e.ability().ordinal());
            }
            case BLOCK_DESTROYED -> {
                d.writeShort(e.col());
                d.writeShort(e.row());
            }
            case WALL_REJECTED -> {
                d.writeInt(e.heroId());
                d.writeShort(e.col());
                d.writeShort(e.row());
            }
            case WALL_PLACED -> {
                d.writeInt(e.heroId());
                d.writeShort(e.col());
                d.writeShort(e.row());
            }
            case CRYSTAL_SPAWNED -> {
                // sin payload: la posición del cristal viaja en el Snapshot
            }
            case CRYSTAL_PICKED -> d.writeInt(e.heroId());
            case HERO_DIED -> d.writeInt(e.heroId());
            case HERO_RESPAWNED -> d.writeInt(e.heroId());
            case CRYSTAL_DROPPED -> d.writeInt(e.heroId());
            case CRYSTAL_DEPOSITED -> d.writeInt(e.heroId());
            case GUARD_ALERTED -> {
                d.writeInt(e.guardId());
                d.writeInt(e.heroId());
            }
            case GUARD_LOST_TARGET -> d.writeInt(e.guardId());
            case TRAP_PLACED -> {
                d.writeInt(e.heroId());
                d.writeShort(e.col());
                d.writeShort(e.row());
            }
            case TRAP_EXPLODED -> {
                d.writeShort(e.col());
                d.writeShort(e.row());
            }
            case BONUS_SPAWNED -> {
                // la posición viaja en el Snapshot; el tipo (V6) elige el
                // efecto de aparición en el cliente
                d.writeByte(e.bonusType());
            }
            case BONUS_PICKED -> {
                d.writeInt(e.heroId());
                // V6: tipo del bonus para la variante de SFX (doc 16 §2).
                d.writeByte(e.bonusType());
            }
            case COUNTDOWN_STARTED -> d.writeInt(e.heroId());
            case COUNTDOWN_CANCELLED -> d.writeInt(e.heroId());
            case SUDDEN_DEATH -> {
                // sin payload: estado global de la partida (F3 fase 6)
            }
            // F4 fase 5 (V6, doc 16 §6): eventos de las mecánicas M1-M9.
            case NOISE_EMITTED -> {
                d.writeInt(e.heroId());
                d.writeShort(e.col());
                d.writeShort(e.row());
                d.writeShort(e.radius());
                d.writeByte(e.source());
            }
            case SURGE_WARNING -> d.writeShort(e.seconds());
            case SURGE_FIRED -> {
                // sin payload: los cristales de la ráfaga viajan en el Snapshot
            }
            case LEADER_MARKED -> d.writeInt(e.heroId());
            case LEADER_CLEARED -> {
                // sin payload
            }
            case BARREL_EXPLODED -> {
                d.writeShort(e.col());
                d.writeShort(e.row());
            }
            case DASH_USED -> d.writeInt(e.heroId());
            case AWARDS_COMPUTED -> {
                d.writeByte(e.awards().size());
                for (GameEventMsg.Award award : e.awards()) {
                    d.writeInt(award.heroId());
                    d.writeByte(award.titleCode());
                }
            }
        }
    }

    private static void writeMatchEnd(MatchEnd m, DataOutputStream d) throws IOException {
        d.writeInt(m.winnerId());
        d.writeByte(m.results().size());
        for (MatchEnd.PlayerResult r : m.results()) {
            d.writeInt(r.playerId());
            d.writeInt(r.kills());
            d.writeInt(r.crystals());
            // F4 fase 5 (V6, S10): stats ampliadas de la pantalla final.
            d.writeInt(r.deaths());
            d.writeInt(r.blocksBroken());
            d.writeInt(r.damageDealt());
        }
    }

    // ------------------------------------------------------------------
    // Decodificación
    // ------------------------------------------------------------------

    private static Message decodeBody(byte[] body) throws IOException, ProtocolException {
        DataInputStream d = new DataInputStream(new ByteArrayInputStream(body));
        int typeCode;
        try {
            typeCode = d.readUnsignedByte();
        } catch (EOFException e) {
            throw new ProtocolException("cuerpo sin byte de tipo", e);
        }
        MessageType type = MessageType.fromCode(typeCode);
        if (type == null) {
            throw new ProtocolException("tipo de mensaje desconocido: " + typeCode);
        }
        try {
            return switch (type) {
                case HELLO -> readHello(d);
                case CHOOSE_CLASS ->
                        new ChooseClass(enumAt(HeroClass.class, d.readUnsignedByte(), "clase"));
                case READY_TOGGLE -> new ReadyToggle(d.readBoolean());
                case CONFIGURE_MATCH -> new ConfigureMatch(
                        enumAt(MapStyle.class, d.readUnsignedByte(), "estilo de mapa"),
                        enumAt(GameMode.class, d.readUnsignedByte(), "modo"));
                case MOVE_INTENT -> new MoveIntent(d.readInt(), d.readInt());
                case SHOOT_INTENT -> new ShootIntent(
                        enumAt(Direction.class, d.readUnsignedByte(), "dirección"));
                case ABILITY_INTENT -> readAbilityIntent(d);
                case PING -> new Ping(d.readLong());
                case LEAVE -> new Leave();
                case HELLO_ACCEPTED -> new HelloAccepted(d.readInt(), d.readBoolean());
                case ROOM_JOINED -> new RoomJoined(d.readUTF(), d.readInt(), d.readUnsignedByte());
                case ROOM_UPDATE -> readRoomUpdate(d);
                case MATCH_START -> readMatchStart(d);
                case SNAPSHOT -> readSnapshot(d);
                case GAME_EVENT -> readGameEvent(d);
                case MATCH_END -> readMatchEnd(d);
                case PONG -> new Pong(d.readLong());
                case ERROR_MSG -> new ErrorMsg(
                        enumAt(ErrorCode.class, d.readUnsignedByte(), "código de error"));
                // F3 fase 7: salas múltiples.
                case QUICK_PLAY -> new QuickPlay();
                case CREATE_ROOM -> new CreateRoom(
                        enumAt(RoomVisibility.class, d.readUnsignedByte(), "visibilidad"));
                case JOIN_ROOM -> new JoinRoom(d.readUTF());
                case LIST_ROOMS -> new ListRooms();
                case REMATCH -> new Rematch();
                case ROOM_LIST -> readRoomList(d);
                // F4 fase 5 (V6, apéndice): opciones de la partida.
                case SET_MATCH_OPTIONS -> new SetMatchOptions(
                        Features.fromMask(d.readUnsignedShort()),
                        enumAt(Mutator.class, d.readUnsignedByte(), "mutador"));
                // F4 fase 8 (V8, apéndice): esquiva (M9) — sin payload.
                case DASH_INTENT -> new DashIntent();
            };
        } catch (EOFException e) {
            throw new ProtocolException("payload truncado de " + type, e);
        } catch (UTFDataFormatException e) {
            throw new ProtocolException("cadena UTF inválida en " + type, e);
        }
    }

    private static Hello readHello(DataInputStream d) throws IOException {
        return new Hello(d.readInt(), d.readUTF(), d.readUTF());
    }

    private static AbilityIntent readAbilityIntent(DataInputStream d)
            throws IOException, ProtocolException {
        int code = d.readUnsignedByte();
        return code == ENUM_ABSENT ? new AbilityIntent(null)
                : new AbilityIntent(enumAt(Direction.class, code, "dirección"));
    }

    private static RoomUpdate readRoomUpdate(DataInputStream d) throws IOException, ProtocolException {
        String code = d.readUTF();
        int count = d.readUnsignedByte();
        List<RoomUpdate.RoomPlayer> players = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int id = d.readInt();
            String name = d.readUTF();
            int slot = d.readUnsignedByte();
            int classCode = d.readUnsignedByte();
            HeroClass heroClass = classCode == ENUM_ABSENT
                    ? null : enumAt(HeroClass.class, classCode, "clase");
            boolean ready = d.readBoolean();
            boolean isHost = d.readBoolean();
            players.add(new RoomUpdate.RoomPlayer(id, name, slot, heroClass, ready, isHost));
        }
        MapStyle mapStyle = enumAt(MapStyle.class, d.readUnsignedByte(), "estilo de mapa");
        GameMode mode = enumAt(GameMode.class, d.readUnsignedByte(), "modo");
        RoomState state = enumAt(RoomState.class, d.readUnsignedByte(), "estado de sala");
        long seed = d.readLong();
        RoomVisibility visibility = enumAt(RoomVisibility.class, d.readUnsignedByte(), "visibilidad");
        // F4 fase 5 (V6, apéndice): opciones elegidas en el lobby.
        Mutator mutator = enumAt(Mutator.class, d.readUnsignedByte(), "mutador");
        Features features = Features.fromMask(d.readUnsignedShort());
        return new RoomUpdate(code, players, mapStyle, mode, state, seed, visibility,
                mutator, features);
    }

    /** Lee la lista de salas públicas (F3 fase 7). */
    private static RoomList readRoomList(DataInputStream d)
            throws IOException, ProtocolException {
        int count = d.readInt();
        List<RoomInfo> rooms = new ArrayList<>(Math.min(count, 64));
        for (int i = 0; i < count; i++) {
            String code = d.readUTF();
            int players = d.readInt();
            int maxPlayers = d.readInt();
            MapStyle mapStyle = enumAt(MapStyle.class, d.readUnsignedByte(), "estilo de mapa");
            RoomState state = enumAt(RoomState.class, d.readUnsignedByte(), "estado de sala");
            rooms.add(new RoomInfo(code, players, maxPlayers, mapStyle, state));
        }
        return new RoomList(rooms);
    }

    private static MatchStart readMatchStart(DataInputStream d)
            throws IOException, ProtocolException {
        long seed = d.readLong();
        MapStyle style = enumAt(MapStyle.class, d.readUnsignedByte(), "estilo de mapa");
        int cols = d.readUnsignedByte();
        int rows = d.readUnsignedByte();
        byte[] grid = new byte[cols * rows];
        d.readFully(grid);
        MatchStart.Cell core = readCell(d);
        int spawnCount = d.readUnsignedByte();
        List<MatchStart.Cell> spawns = new ArrayList<>(spawnCount);
        for (int i = 0; i < spawnCount; i++) {
            spawns.add(readCell(d));
        }
        int zoneCount = d.readUnsignedByte();
        List<List<MatchStart.Cell>> zonas = new ArrayList<>(zoneCount);
        for (int i = 0; i < zoneCount; i++) {
            int size = d.readUnsignedShort();
            List<MatchStart.Cell> zona = new ArrayList<>(size);
            for (int j = 0; j < size; j++) {
                zona.add(readCell(d));
            }
            zonas.add(zona);
        }
        int hostId = d.readInt();
        // F4 fase 5 (V6, apéndice): las opciones con las que se juega.
        Features features = Features.fromMask(d.readUnsignedShort());
        Mutator mutator = enumAt(Mutator.class, d.readUnsignedByte(), "mutador");
        return new MatchStart(seed, style, cols, rows, grid, core, spawns, zonas, hostId,
                features, mutator);
    }

    private static MatchStart.Cell readCell(DataInputStream d) throws IOException {
        return new MatchStart.Cell(d.readUnsignedShort(), d.readUnsignedShort());
    }

    private static Snapshot readSnapshot(DataInputStream d)
            throws IOException, ProtocolException {
        long tick = d.readLong();
        int heroCount = d.readUnsignedByte();
        List<Snapshot.SnapshotHero> heroes = new ArrayList<>(heroCount);
        for (int i = 0; i < heroCount; i++) {
            int id = d.readInt();
            short x = d.readShort();
            short y = d.readShort();
            short hp = d.readShort();
            boolean alive = d.readBoolean();
            HeroState state = enumAt(HeroState.class, d.readUnsignedByte(), "estado de héroe");
            HeroClass heroClass = enumAt(HeroClass.class, d.readUnsignedByte(), "clase");
            int carried = d.readInt();
            int deposited = d.readInt();
            int respawnTicks = d.readInt();
            // Fase 4: efectos de bonus activos (RF-19/20).
            boolean camouflaged = d.readBoolean();
            short boosterTicks = d.readShort();
            short superchargeTicks = d.readShort();
            heroes.add(new Snapshot.SnapshotHero(id, x, y, hp, alive, state, heroClass,
                    carried, deposited, respawnTicks, camouflaged, boosterTicks,
                    superchargeTicks));
        }
        int projectileCount = d.readUnsignedByte();
        List<Snapshot.SnapshotProjectile> projectiles = new ArrayList<>(projectileCount);
        for (int i = 0; i < projectileCount; i++) {
            int id = d.readInt();
            short x = d.readShort();
            short y = d.readShort();
            Direction direction = enumAt(Direction.class, d.readUnsignedByte(), "dirección");
            projectiles.add(new Snapshot.SnapshotProjectile(id, x, y, direction));
        }
        int crystalCount = d.readUnsignedByte();
        List<Snapshot.SnapshotCrystal> crystals = new ArrayList<>(crystalCount);
        for (int i = 0; i < crystalCount; i++) {
            int id = d.readInt();
            short x = d.readShort();
            short y = d.readShort();
            int carrierId = d.readInt();
            // V7 (F4 M5): kind del cristal (1 normal, 3 mayor). Se valida
            // aquí —no en el record— para que un byte corrupto o un emisor
            // futuro pete en la puerta con un ProtocolException claro.
            int kind = d.readInt();
            if (kind != ve.ucab.crystalheist.item.Crystal.KIND_NORMAL
                    && kind != ve.ucab.crystalheist.item.Crystal.KIND_MAYOR) {
                throw new ProtocolException("código de cristal inválido: " + kind);
            }
            crystals.add(new Snapshot.SnapshotCrystal(id, x, y, carrierId, kind));
        }
        int guardCount = d.readUnsignedByte();
        List<Snapshot.SnapshotGuard> guards = new ArrayList<>(guardCount);
        for (int i = 0; i < guardCount; i++) {
            int id = d.readInt();
            short x = d.readShort();
            short y = d.readShort();
            short hp = d.readShort();
            GuardStateType state = enumAt(GuardStateType.class, d.readUnsignedByte(),
                    "estado de guardia");
            short facingX = d.readShort();
            short facingY = d.readShort();
            // V9 (F4 M7): variante del guardia. Se valida aquí —no en el
            // record— para que un byte corrupto pete en la puerta con un
            // ProtocolException claro (mismo criterio que el kind de cristal).
            int kind = d.readUnsignedByte();
            if (kind > 1) {
                throw new ProtocolException("código de guardia inválido: " + kind);
            }
            guards.add(new Snapshot.SnapshotGuard(id, x, y, hp, state, facingX, facingY,
                    kind));
        }
        int trapCount = d.readUnsignedByte();
        List<Snapshot.SnapshotTrap> traps = new ArrayList<>(trapCount);
        for (int i = 0; i < trapCount; i++) {
            int id = d.readInt();
            short col = d.readShort();
            short row = d.readShort();
            traps.add(new Snapshot.SnapshotTrap(id, col, row));
        }
        int bonusCount = d.readUnsignedByte();
        List<Snapshot.SnapshotBonus> bonuses = new ArrayList<>(bonusCount);
        for (int i = 0; i < bonusCount; i++) {
            int id = d.readInt();
            short x = d.readShort();
            short y = d.readShort();
            int typeCode = d.readUnsignedByte();
            if (typeCode > Bonus.CODE_CAMOUFLAGE) {
                throw new ProtocolException("código de bonus inválido: " + typeCode);
            }
            bonuses.add(new Snapshot.SnapshotBonus(id, x, y, typeCode));
        }
        int cameraCount = d.readUnsignedByte();
        List<Snapshot.SnapshotCamera> cameras = new ArrayList<>(cameraCount);
        for (int i = 0; i < cameraCount; i++) {
            int id = d.readInt();
            short x = d.readShort();
            short y = d.readShort();
            short angleTenths = d.readShort();
            cameras.add(new Snapshot.SnapshotCamera(id, x, y, angleTenths));
        }
        return new Snapshot(tick, heroes, projectiles, crystals, guards, traps, bonuses,
                cameras);
    }

    private static GameEventMsg readGameEvent(DataInputStream d)
            throws IOException, ProtocolException {
        EventKind kind = enumAt(EventKind.class, d.readUnsignedByte(), "tipo de evento");
        return switch (kind) {
            case HERO_DAMAGED ->
                    GameEventMsg.heroDamaged(d.readInt(), d.readInt());
            case ABILITY_USED -> GameEventMsg.abilityUsed(d.readInt(),
                    enumAt(AbilityType.class, d.readUnsignedByte(), "habilidad"));
            case BLOCK_DESTROYED ->
                    GameEventMsg.blockDestroyed(d.readUnsignedShort(), d.readUnsignedShort());
            case WALL_REJECTED -> GameEventMsg.wallRejected(d.readInt(),
                    d.readUnsignedShort(), d.readUnsignedShort());
            case WALL_PLACED -> GameEventMsg.wallPlaced(d.readInt(),
                    d.readUnsignedShort(), d.readUnsignedShort());
            case CRYSTAL_SPAWNED -> GameEventMsg.crystalSpawned();
            case CRYSTAL_PICKED -> GameEventMsg.crystalPicked(d.readInt());
            case HERO_DIED -> GameEventMsg.heroDied(d.readInt());
            case HERO_RESPAWNED -> GameEventMsg.heroRespawned(d.readInt());
            case CRYSTAL_DROPPED -> GameEventMsg.crystalDropped(d.readInt());
            case CRYSTAL_DEPOSITED -> GameEventMsg.crystalDeposited(d.readInt());
            case GUARD_ALERTED ->
                    GameEventMsg.guardAlerted(d.readInt(), d.readInt());
            case GUARD_LOST_TARGET -> GameEventMsg.guardLostTarget(d.readInt());
            case TRAP_PLACED -> GameEventMsg.trapPlaced(d.readInt(),
                    d.readUnsignedShort(), d.readUnsignedShort());
            case TRAP_EXPLODED ->
                    GameEventMsg.trapExploded(d.readUnsignedShort(), d.readUnsignedShort());
            case BONUS_SPAWNED -> GameEventMsg.bonusSpawned(readBonusType(d));
            case BONUS_PICKED -> GameEventMsg.bonusPicked(d.readInt(), readBonusType(d));
            case COUNTDOWN_STARTED -> GameEventMsg.countdownStarted(d.readInt());
            case COUNTDOWN_CANCELLED -> GameEventMsg.countdownCancelled(d.readInt());
            case SUDDEN_DEATH -> GameEventMsg.suddenDeath();
            // F4 fase 5 (V6, doc 16 §6): eventos de las mecánicas M1-M9.
            case NOISE_EMITTED -> GameEventMsg.noiseEmitted(d.readInt(),
                    d.readUnsignedShort(), d.readUnsignedShort(),
                    d.readShort(), d.readUnsignedByte());
            case SURGE_WARNING -> GameEventMsg.surgeWarning(d.readShort());
            case SURGE_FIRED -> GameEventMsg.surgeFired();
            case LEADER_MARKED -> GameEventMsg.leaderMarked(d.readInt());
            case LEADER_CLEARED -> GameEventMsg.leaderCleared();
            case BARREL_EXPLODED -> GameEventMsg.barrelExploded(
                    d.readUnsignedShort(), d.readUnsignedShort());
            case DASH_USED -> GameEventMsg.dashUsed(d.readInt());
            case AWARDS_COMPUTED -> {
                int awardCount = d.readUnsignedByte();
                List<GameEventMsg.Award> awards = new ArrayList<>(awardCount);
                for (int i = 0; i < awardCount; i++) {
                    awards.add(new GameEventMsg.Award(d.readInt(), d.readUnsignedByte()));
                }
                yield GameEventMsg.awardsComputed(awards);
            }
        };
    }

    /**
     * Lee el código de tipo de bonus de un evento V6, rechazando códigos
     * fuera de {@code 0..CODE_CAMOUFLAGE} (mismo criterio que el snapshot).
     */
    private static int readBonusType(DataInputStream d) throws ProtocolException, IOException {
        int typeCode = d.readUnsignedByte();
        if (typeCode > Bonus.CODE_CAMOUFLAGE) {
            throw new ProtocolException("código de bonus inválido: " + typeCode);
        }
        return typeCode;
    }

    private static MatchEnd readMatchEnd(DataInputStream d) throws IOException {
        int winnerId = d.readInt();
        int count = d.readUnsignedByte();
        List<MatchEnd.PlayerResult> results = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            results.add(new MatchEnd.PlayerResult(d.readInt(), d.readInt(), d.readInt(),
                    d.readInt(), d.readInt(), d.readInt()));
        }
        return new MatchEnd(winnerId, results);
    }

    /**
     * Convierte un byte de enum en constante, rechazando códigos fuera de
     * rango con {@link ProtocolException}.
     */
    private static <E extends Enum<E>> E enumAt(Class<E> cls, int code, String qué)
            throws ProtocolException {
        E[] values = cls.getEnumConstants();
        if (code < 0 || code >= values.length) {
            throw new ProtocolException("código " + qué + " inválido: " + code);
        }
        return values[code];
    }
}
