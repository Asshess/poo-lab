package ve.ucab.crystalheist.net;

/**
 * Intención de esquiva (F4 M9, doc 16 §M9; contrato V8): el cliente pide al
 * servidor ejecutar el salto corto (tecla Shift, fija y documentada). <b>Sin
 * payload</b>: la dirección la resuelve el servidor con la mirada del héroe
 * y él valida interruptor, clase (el Tanque no lo tiene), peso y cooldown
 * (regla 1 de {@code AGENTS.md}: el cliente solo expresa la intención; el
 * {@link ve.ucab.crystalheist.World} decide). El cliente predice solo para
 * display: el SFX y el polvo nacen del evento {@code DASH_USED} que vuelve
 * del servidor, no de la pulsación.
 */
public record DashIntent() implements Message {

    /** Tipo de mensaje: {@link MessageType#DASH_INTENT}. */
    @Override
    public MessageType type() {
        return MessageType.DASH_INTENT;
    }
}