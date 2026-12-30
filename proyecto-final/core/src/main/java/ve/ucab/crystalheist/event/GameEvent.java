package ve.ucab.crystalheist.event;

/**
 * Evento de juego: el puente entre la lógica del {@code World}, la red y los
 * efectos del cliente (doc 02, sección 6). El {@code World} los emite en
 * cada tick y el consumidor (la {@code LocalSession} en F1, el
 * {@code GameServer} en F2) los drena y los convierte en sonido, efectos o
 * mensajes de protocolo.
 *
 * <p>Catálogo completo en el doc 02 §6 (HeroDamaged, BlockDestroyed,
 * AbilityUsed, CountdownStarted, MatchEnded, ...). Cada subtipo se añade en
 * la fase que lo produce, como {@code record} inmutable.</p>
 */
public interface GameEvent {
}
