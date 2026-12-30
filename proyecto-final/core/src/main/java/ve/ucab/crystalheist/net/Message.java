package ve.ucab.crystalheist.net;

/**
 * Un mensaje del protocolo cliente-servidor.
 *
 * <p>Cada subtipo es un {@code record} inmutable con sus campos de red. El
 * codec ({@link MessageCodec}) los codifica en el framing
 * {@code [int longitud][byte tipo][payload]} del doc 04 §4; cada subtipo
 * declara su {@link #type()} para el byte de red.</p>
 */
public sealed interface Message
        permits Hello, HelloAccepted, RoomJoined, RoomUpdate, ChooseClass,
                ReadyToggle, ConfigureMatch, MatchStart, MoveIntent,
                ShootIntent, AbilityIntent, Snapshot, GameEventMsg, MatchEnd,
                Ping, Pong, Leave, ErrorMsg,
                QuickPlay, CreateRoom, JoinRoom, ListRooms, Rematch, RoomList,
                SetMatchOptions, DashIntent {

    /** @return el tipo de red de este mensaje (byte de framing). */
    MessageType type();
}
