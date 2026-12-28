package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.map.FixedMapGenerator;
import ve.ucab.crystalheist.net.ChooseClass;
import ve.ucab.crystalheist.net.ConnectionTarget;
import ve.ucab.crystalheist.net.MoveIntent;
import ve.ucab.crystalheist.net.ReadyToggle;
import ve.ucab.crystalheist.net.Snapshot;
import ve.ucab.crystalheist.server.GameServer;
import ve.ucab.crystalheist.server.ServerConfig;
import ve.ucab.crystalheist.util.SystemClock;

/**
 * Tests del {@link EmbeddedServer} y de la integración de red del cliente
 * (fase 5, tarea 2.12): arranque en hilo, puerto ocupado, conteo de
 * jugadores, cierre con {@code SERVIDOR_CERRADO}, IPv4 locales y una
 * partida completa de 3 {@link NetSession} contra el servidor embebido
 * (incluida una con {@link LaggySocket}: 200 ms ida/vuelta y 5 % de pérdida
 * de snapshots).
 */
class EmbeddedServerTest {

    private static final int COUNTDOWN_MILLIS = 300;

    private static EmbeddedServer shortServer() {
        // maxRooms = 1: el servidor LAN/embebido es de sala única (auto-join
        // tras el Hello y roomCode() fijo), F3 fase 7.
        ServerConfig cfg = new ServerConfig(0, "", 16, 16, 60,
                3000, 10_000, 10_000, 64, 900, COUNTDOWN_MILLIS, 1, 5_000, 600_000, false);
        return new EmbeddedServer(new GameServer(cfg, new SystemClock(),
                new FixedMapGenerator(), new Random(11L)));
    }

    @Test
    void arrancaEnUnHiloYCuentaConexiones() throws Exception {
        EmbeddedServer server = shortServer();
        server.start();
        NetSession ana = NetSession.connect("127.0.0.1", server.port(), "Ana", "");
        try {
            assertTrue(server.isRunning());
            assertTrue(server.port() > 0, "con puerto 0 el sistema elige uno libre");
            assertNotNull(server.roomCode());
            assertFalse(server.roomCode().isEmpty());
            esperar(() -> ana.state() == NetSession.State.LOBBY, 3000);
            assertEquals(NetSession.State.LOBBY, ana.state());
            esperar(() -> server.playersConnected() == 1, 2000);
            assertEquals(1, server.playersConnected());
        } finally {
            ana.close();
            server.close();
        }
        assertFalse(server.isRunning(), "close() lo detiene");
    }

    @Test
    void unPuertoOcupadoFallaConMensajeClaroDePuertoEnUso() throws Exception {
        ServerSocket ocupado = new ServerSocket(0);
        int puerto = ocupado.getLocalPort();
        ServerConfig cfg = new ServerConfig(puerto, "", 16, 16, 60,
                3000, 10_000, 10_000, 64, 900, COUNTDOWN_MILLIS, 1, 5_000, 600_000, false);
        EmbeddedServer server = new EmbeddedServer(new GameServer(cfg, new SystemClock(),
                new FixedMapGenerator(), new Random(1L)));
        try {
            IOException error = assertThrows(IOException.class, server::start);
            String mensaje = MainView.describeHostError(error);
            assertTrue(mensaje.contains("Puerto en uso"),
                    "el menú debe mostrar \"Puerto en uso\", no el error técnico: " + mensaje);
            assertFalse(server.isRunning());
        } finally {
            ocupado.close();
            server.close();
        }
    }

    @Test
    void alCerrarElServidorEmbebidoElClienteRecibeServidorCerrado() throws Exception {
        EmbeddedServer server = shortServer();
        server.start();
        NetSession ana = NetSession.connect("127.0.0.1", server.port(), "Ana", "");
        try {
            esperar(() -> ana.state() == NetSession.State.LOBBY, 3000);
            server.close();
            esperar(() -> ana.state() == NetSession.State.DISCONNECTED, 3000);
            assertEquals(NetSession.State.DISCONNECTED, ana.state());
            assertEquals("El anfitrión cerró la partida", ana.errorMessage());
        } finally {
            ana.close();
            server.close();
        }
    }

    @Test
    void isLanIpv4FiltraLoopbackIPv6YDireccionesPublicas() throws Exception {
        assertTrue(EmbeddedServer.isLanIpv4(InetAddress.getByName("192.168.1.20")));
        assertTrue(EmbeddedServer.isLanIpv4(InetAddress.getByName("10.0.0.5")));
        assertTrue(EmbeddedServer.isLanIpv4(InetAddress.getByName("172.16.3.4")));
        assertFalse(EmbeddedServer.isLanIpv4(InetAddress.getByName("127.0.0.1")));
        assertFalse(EmbeddedServer.isLanIpv4(InetAddress.getByName("8.8.8.8")));
        assertFalse(EmbeddedServer.isLanIpv4(InetAddress.getByName("::1")));
        assertFalse(EmbeddedServer.isLanIpv4(InetAddress.getByName("fe80::1")));
    }

    @Test
    void localIpv4OmiteLoopbackIPv6YPuentesVirtualesYOrdenaFisicasPrimero() {
        List<String> ips = EmbeddedServer.localIpv4();
        boolean vistaNoFisica = false;
        for (String linea : ips) {
            assertTrue(linea.contains(": "), "formato 'adaptador: ip': " + linea);
            assertFalse(linea.contains("127.0.0.1"), "sin loopback: " + linea);
            assertFalse(linea.contains("::"), "sin IPv6: " + linea);
            String adaptador = linea.substring(0, linea.indexOf(':'));
            assertFalse(EmbeddedServer.isVirtualBridge(adaptador),
                    "sin puentes de Docker/VM que tapen la IP real: " + linea);
            boolean fisica = EmbeddedServer.isPhysicalAdapter(linea);
            if (fisica) {
                assertFalse(vistaNoFisica,
                        "una física no puede salir después de una VPN: " + linea + " en " + ips);
            } else {
                vistaNoFisica = true;
            }
        }
    }

    @Test
    void clasificaAdaptadoresFisicosYPuentesVirtuales() {
        assertTrue(EmbeddedServer.isPhysicalAdapter("enp14s0: 192.168.0.88"));
        assertTrue(EmbeddedServer.isPhysicalAdapter("wlp2s0: 192.168.1.7"));
        assertTrue(EmbeddedServer.isPhysicalAdapter("eth0: 10.0.0.4"));
        assertTrue(EmbeddedServer.isPhysicalAdapter("wlan0: 10.0.0.9"));
        assertFalse(EmbeddedServer.isPhysicalAdapter("tailscale0: 100.88.193.107"));
        assertTrue(EmbeddedServer.isVirtualBridge("docker0"));
        assertTrue(EmbeddedServer.isVirtualBridge("br-8cc1f4674503"));
        assertTrue(EmbeddedServer.isVirtualBridge("veth1a2b3c"));
        assertTrue(EmbeddedServer.isVirtualBridge("virbr0"));
        assertFalse(EmbeddedServer.isVirtualBridge("enp14s0"));
        assertFalse(EmbeddedServer.isVirtualBridge("tailscale0"));
    }

    @Test
    void tresClientesCompletanLobbyYPartidaContraElServidorEmbebido() throws Exception {
        EmbeddedServer server = shortServer();
        server.start();
        NetSession ana = NetSession.connect("127.0.0.1", server.port(), "Ana", "");
        NetSession luis = NetSession.connect("127.0.0.1", server.port(), "Luis", "");
        NetSession sofi = NetSession.connect("127.0.0.1", server.port(), "Sofi", "");
        try {
            esperar(() -> enLobby(ana) && enLobby(luis) && enLobby(sofi), 5000);
            assertEquals(NetSession.State.LOBBY, ana.state());
            prepararPartida(ana, luis, sofi);
            esperar(() -> enPartida(ana) && enPartida(luis) && enPartida(sofi), 6000);
            assertEquals(NetSession.State.MATCH, ana.state());
            assertNotNull(ana.matchStart(), "MatchStart llegó a la ventana del anfitrión");
            assertNotNull(luis.matchStart());
            assertNotNull(sofi.matchStart());

            esperar(() -> ana.snapshotBuffer().latest() != null, 3000);
            assertNotNull(ana.snapshotBuffer().latest(), "el servidor envía snapshots");
            // Ana se mueve al oeste: el snapshot (posición absoluta) lo refleja
            int spawnCol = ana.matchStart().spawns().get(ana.slot()).col();
            ana.send(new MoveIntent(MoveIntent.WEST_BIT, 1));
            esperar(() -> heroX(ana) < spawnCol * 10 + 5, 4000);
            assertTrue(heroX(ana) < spawnCol * 10 + 5,
                    "el héroe local debe moverse al oeste en el snapshot");
        } finally {
            cerrar(ana, luis, sofi);
            server.close();
        }
    }

    @Test
    void laPartidaSigueConLatenciaDe200MsYPerdidaDeSnapshots() throws Exception {
        EmbeddedServer server = shortServer();
        server.start();
        NetSession ana = NetSession.connect(ConnectionTarget.local(server.port()), "Ana", "",
                200);
        NetSession luis = NetSession.connect("127.0.0.1", server.port(), "Luis", "");
        NetSession sofi = NetSession.connect("127.0.0.1", server.port(), "Sofi", "");
        try {
            esperar(() -> enLobby(ana) && enLobby(luis) && enLobby(sofi), 6000);
            assertEquals(NetSession.State.LOBBY, ana.state(),
                    "con 200 ms de ida y vuelta el Hello y el lobby llegan igual");
            prepararPartida(ana, luis, sofi);
            esperar(() -> enPartida(ana) && enPartida(luis) && enPartida(sofi), 7000);
            assertNotNull(ana.matchStart(), "MatchStart llega con la latencia simulada");

            // El Ping debe atravesar el LaggySocket (no esquivarlo): medido ~200 ms.
            esperar(() -> ana.pingMillis() >= 0, 4500);
            assertTrue(ana.pingMillis() >= 150 && ana.pingMillis() <= 450,
                    "ping medido con --lag 200: " + ana.pingMillis() + " ms");

            // Los snapshots siguen llegando (20 Hz nominal; con 5 % de pérdida
            // deben verse muchos ticks distintos en 1.2 s).
            Set<Long> ticks = new HashSet<>();
            long fin = System.currentTimeMillis() + 1200;
            while (System.currentTimeMillis() < fin) {
                Snapshot snap = ana.snapshotBuffer().latest();
                if (snap != null) {
                    ticks.add(snap.tick());
                }
                Thread.sleep(20);
            }
            assertTrue(ticks.size() >= 10,
                    "con 5 % de pérdida los snapshots siguen fluyendo (" + ticks.size()
                            + " ticks distintos en 1.2 s)");

            // Y el héroe no se queda congelado: el siguiente snapshot que
            // llega trae la posición absoluta tras el MoveIntent.
            int spawnCol = ana.matchStart().spawns().get(ana.slot()).col();
            ana.send(new MoveIntent(MoveIntent.WEST_BIT, 1));
            esperar(() -> heroX(ana) < spawnCol * 10 + 5, 5000);
            assertTrue(heroX(ana) < spawnCol * 10 + 5,
                    "el héroe se mueve aunque se pierdan snapshots");
        } finally {
            cerrar(ana, luis, sofi);
            server.close();
        }
    }

    private static void prepararPartida(NetSession ana, NetSession luis, NetSession sofi) {
        ana.send(new ChooseClass(HeroClass.SHOOTER));
        luis.send(new ChooseClass(HeroClass.TANK));
        sofi.send(new ChooseClass(HeroClass.SABOTEUR));
        ana.send(new ReadyToggle(true));
        luis.send(new ReadyToggle(true));
        sofi.send(new ReadyToggle(true));
    }

    private static boolean enLobby(NetSession session) {
        return session.state() == NetSession.State.LOBBY;
    }

    private static boolean enPartida(NetSession session) {
        return session.state() == NetSession.State.MATCH;
    }

    /** X en décimas del héroe local en el último snapshot (o MAX si aún no hay). */
    private static int heroX(NetSession session) {
        Snapshot snap = session.snapshotBuffer().latest();
        if (snap == null) {
            return Integer.MAX_VALUE;
        }
        for (Snapshot.SnapshotHero hero : snap.heroes()) {
            if (hero.id() == session.localId()) {
                return hero.xTenths();
            }
        }
        return Integer.MAX_VALUE;
    }

    private static void cerrar(NetSession... sessions) {
        for (NetSession session : sessions) {
            if (session != null) {
                session.close();
            }
        }
    }

    private static void esperar(BooleanSupplier condition, long timeoutMillis)
            throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMillis;
        while (!condition.getAsBoolean() && System.currentTimeMillis() < end) {
            Thread.sleep(20);
        }
    }
}
