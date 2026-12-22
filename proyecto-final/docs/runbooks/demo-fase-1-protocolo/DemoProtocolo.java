import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.List;
import java.util.stream.IntStream;
import ve.ucab.crystalheist.ability.AbilityType;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.map.DestructibleBlock;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.Tile;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Direction;
import ve.ucab.crystalheist.net.EventKind;
import ve.ucab.crystalheist.net.GameEventMsg;
import ve.ucab.crystalheist.net.Hello;
import ve.ucab.crystalheist.net.HeroState;
import ve.ucab.crystalheist.net.MapStyle;
import ve.ucab.crystalheist.net.MatchStart;
import ve.ucab.crystalheist.net.Message;
import ve.ucab.crystalheist.net.MessageCodec;
import ve.ucab.crystalheist.net.MoveIntent;
import ve.ucab.crystalheist.net.Ping;
import ve.ucab.crystalheist.net.Snapshot;
import ve.ucab.crystalheist.rules.GameConfig;

/** Recorrido en vivo del protocolo de la fase 1, fuera de JUnit. */
public final class DemoProtocolo {

    private DemoProtocolo() {
    }

    private static byte[] wire(Message m) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MessageCodec.write(m, new DataOutputStream(out));
        byte[] raw = out.toByteArray();
        Message back = MessageCodec.read(
                new DataInputStream(new ByteArrayInputStream(raw)));
        if (!m.equals(back)) {
            throw new AssertionError("ida y vuelta distinta para " + m.type());
        }
        return raw;
    }

    public static void main(String[] args) throws Exception {
        WorldMap mapa = MapLoader.loadVault01();
        int total = mapa.width() * mapa.height();
        System.out.println("vault01: " + mapa.width() + "x" + mapa.height()
                + " (" + total + " casillas, " + mapa.crateCount() + " bloques destructibles)");

        // MatchStart con la cuadrícula real, byte a byte
        byte[] grid = new byte[total];
        for (int r = 0; r < mapa.height(); r++) {
            for (int c = 0; c < mapa.width(); c++) {
                grid[r * mapa.width() + c] = mapa.tileAt(c, r).code();
            }
        }
        MatchStart ms = new MatchStart(12345L, MapStyle.LABERINTO,
                mapa.width(), mapa.height(), grid,
                new MatchStart.Cell(Math.round(mapa.core().x()), Math.round(mapa.core().y())),
                IntStream.rangeClosed(1, 3).mapToObj(i -> new MatchStart.Cell(
                        Math.round(mapa.spawn(i).x()), Math.round(mapa.spawn(i).y())))
                        .toList(),
                IntStream.rangeClosed(1, 3).mapToObj(i -> mapa.zoneCells(i).stream()
                        .map(v -> new MatchStart.Cell(Math.round(v.x()), Math.round(v.y())))
                        .toList()).toList(),
                0);
        byte[] raw = wire(ms);
        MatchStart dec = (MatchStart) MessageCodec.read(
                new DataInputStream(new ByteArrayInputStream(raw)));
        int mismoCodigo = 0;
        int bloquesHpOk = 0;
        for (int r = 0; r < mapa.height(); r++) {
            for (int c = 0; c < mapa.width(); c++) {
                byte b = dec.grid()[r * mapa.width() + c];
                if (b == mapa.tileAt(c, r).code()) {
                    mismoCodigo++;
                }
                if (mapa.tileAt(c, r) instanceof DestructibleBlock
                        && Tile.fromCode(b) instanceof DestructibleBlock db
                        && db.hp() == GameConfig.CRATE_HP) {
                    bloquesHpOk++;
                }
            }
        }
        System.out.println("MatchStart: " + raw.length
                + " bytes en el alambre (cuadrícula: " + total + " bytes); "
                + "cuadrícula reconstruida " + mismoCodigo + "/" + total
                + "; bloques con HP=" + GameConfig.CRATE_HP + " " + bloquesHpOk + "/"
                + mapa.crateCount() + " — ida y vuelta OK");

        // Los mensajes de juego del DoD: mover, disparar, hacer daño
        System.out.println("MoveIntent(N+O, seq 7): "
                + wire(new MoveIntent(MoveIntent.NORTH_BIT | MoveIntent.WEST_BIT, 7)).length
                + " bytes — OK");
        System.out.println("Snapshot (tick 90, 3 héroes, 1 proyectil): "
                + wire(new Snapshot(90,
                        List.of(
                                new Snapshot.SnapshotHero(0, (short) 125, (short) -34,
                                        (short) 100, true,
                                        HeroState.ACTIVE, HeroClass.SHOOTER),
                                new Snapshot.SnapshotHero(1, (short) 80, (short) 61,
                                        (short) 45, true,
                                        HeroState.ACTIVE, HeroClass.TANK),
                                new Snapshot.SnapshotHero(2, (short) 200, (short) 150,
                                        (short) 0, false,
                                        HeroState.DEAD, HeroClass.SABOTEUR)),
                        List.of(new Snapshot.SnapshotProjectile(1, (short) 130,
                                (short) -40, Direction.EAST)))).length
                + " bytes — OK");
        System.out.println("GameEventMsg(HERO_DAMAGED, id=1, 25 de daño): "
                + wire(new GameEventMsg(EventKind.HERO_DAMAGED, 1, 25,
                        null, 0, 0)).length
                + " bytes — OK");
        System.out.println("GameEventMsg(ABILITY_USED, id=0, Muro): "
                + wire(new GameEventMsg(EventKind.ABILITY_USED, 0, 0,
                        AbilityType.ARTIFICIAL_WALL, 0, 0)).length
                + " bytes — OK");
        System.out.println("Ping(1_766_500_000): "
                + wire(new Ping(1_766_500_000L)).length + " bytes — OK");

        // El saludo completo del cliente, como se enviará en fase 2
        System.out.println("Hello(versión=" + 1 + ", \"Ana\", clave \"\"): "
                + wire(new Hello(1, "Ana", "")).length + " bytes — OK");
        System.out.println("HelloValidator(\"Ana\") → "
                + ve.ucab.crystalheist.net.HelloValidator.validate(new Hello(1, "Ana", ""), ""));
        System.out.println("HelloValidator(versión 2, \"Ana\") → "
                + ve.ucab.crystalheist.net.HelloValidator.validate(new Hello(2, "Ana", ""), ""));
    }
}
