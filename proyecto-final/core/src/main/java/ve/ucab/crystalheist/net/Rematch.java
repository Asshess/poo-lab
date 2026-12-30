package ve.ucab.crystalheist.net;

/**
 * Revancha (F3 fase 7, doc 15 §2): el jugador pulsa "Revancha" en la
 * pantalla de fin y vuelve al lobby ya marcado como listo; cuando los tres
 * la pulsen, la sala arranca la cuenta con un mapa nuevo. Sin payload.
 *
 * <p>Solo tiene efecto en el lobby abierto: en partida el cliente recibe
 * {@code SALA_EN_PARTIDA} y en cuenta regresiva se ignora (ya va a empezar).
 * En la sala única (LAN) la sala ya vuelve al lobby sola al terminar la
 * partida; {@code Rematch} es el gesto explícito del jugador.</p>
 */
public record Rematch() implements Message {

    /** Instancia única (el mensaje no tiene payload). */
    public static final Rematch INSTANCE = new Rematch();

    /** Tipo de mensaje: {@link MessageType#REMATCH}. */
    @Override
    public MessageType type() {
        return MessageType.REMATCH;
    }
}