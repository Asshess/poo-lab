package ve.ucab.crystalheist.net;

/**
 * Visibilidad de una sala (F3 fase 7, doc 15 §3): pública o privada.
 *
 * <p>Viaja en {@link CreateRoom} (elección del anfitrión al crear) y en
 * {@link RoomUpdate} (el lobby la muestra). Las salas públicas salen en la
 * lista de {@link RoomList} y las usa la partida rápida; las privadas solo
 * se entra con su código.</p>
 */
public enum RoomVisibility {

    /** Sale en la lista de salas públicas y la usa "Partida rápida". */
    PUBLIC,
    /** Solo se entra con el código de 4 letras. */
    PRIVATE
}