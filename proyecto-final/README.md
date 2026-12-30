# Crystal Heist 2D

Juego 2D top-down **cliente-servidor en Java** para 3 jugadores en red
(materia de Programación Orientada a Objetos, UCAB). En el Modo Extracción
los 3 jugadores compiten entre sí: cada uno roba cristales del Núcleo de
Energía y los deposita en su propia Zona de Escape; gana el primero en
depositar 10 y conservarlos durante la cuenta regresiva final. Guardias con
IA, bonus, clases (Tirador, Tanque, Saboteador) y mapas generados por semilla.

- Plan y requisitos: [`docs/plan/00-LEEME-PRIMERO.md`](docs/plan/00-LEEME-PRIMERO.md)
- Decisiones en vivo: [`docs/decisiones.md`](docs/decisiones.md)
- Reglas para contribuir: [`AGENTS.md`](AGENTS.md)

## Stack

- Java 21 (LTS), Maven multimódulo
- `core`: dominio puro + protocolo (sin libGDX)
- `server`: servidor headless (salas, game loop, snapshots)
- `client`: libGDX 1.14.2 (render, audio, input, menús)

## Cómo ejecutar

Requiere **Java 21** (LTS) y **Maven 3.9+**. No hace falta configurar nada más
para jugar en local.

```bash
mvn -q clean package               # compila y genera server/target/server.jar y client/target/client.jar
```

### Jugar solo (1 jugador, sin red)

```bash
java -jar client/target/client.jar --mode solo --name Ana
```

### Jugar en red con 3 jugadores (modo Extracción)

1. **Uno aloja** la partida (servidor embebido en su PC):

   ```bash
   java -jar client/target/client.jar --mode host --name Ana
   ```

   La pantalla muestra el código de sala (p. ej. `JLWY`) y los jugadores
   conectados.

2. **Los otros dos conectan** a la IP local de quien aloja (en la misma LAN;
   `ipconfig`/`ifconfig` para verla), o usan **BUSCAR LAN** para que el
   descubrimiento UDP la encuentre sola:

   ```bash
   java -jar client/target/client.jar --host 192.168.1.50 --port 5555 --name Beto
   ```

3. En el lobby cada uno elige clase; cuando los 3 están **listos** empieza la
   partida. Gana quien deposita 10 cristales y los conserva en la cuenta
   regresiva final.

### Servidor dedicado (opcional; el VPS o una PC fija)

```bash
java -jar server/target/server.jar --port 5555 --password CLAVE
```

Flags: `--dev` (panel de interruptores en el lobby), `--seed SEMILLA` (partida
reproducible). Los clientes se conectan con `--host <ip> --port 5555 --key CLAVE`.
`client.properties.example` (en la raíz del repo) fija host/puerto/nombre por
defecto sin argumentos; cópialo a `client.properties`. `--lag 200` simula
latencia. Para el VPS: `VPS_HOST=usuario@host bash deploy.sh`.

### Controles

`WASD`/flechas mover · `J` disparar · `K` habilidad · `SHIFT` esquiva ·
`ESC` pausa/menú · `S` ajustes (desde el menú principal).

## Estructura

```text
proyecto-final/
├── core/       # dominio puro + protocolo (SIN libGDX)
├── server/     # servidor headless
├── client/     # libGDX: render, audio, input
├── docs/       # plan, UML, decisiones, informe
├── AGENTS.md   # reglas de arquitectura y estilo
└── pom.xml     # padre (core, server, client)
```

## Equipo

| Integrante | Roles (ver `docs/plan/11`) |
|---|---|
| (por definir) | |

## Entregables

- Entrega y prueba en clase: **18 de diciembre de 2026**.
- Tag de entrega: `proyecto-final/v1.0`.

## Convenciones

- Ramas `feat/...`, `fix/...`, `docs/...`; nunca directo a `main`.
- Commits `tipo(área): qué cambió`.
- No versionar `target/`, `build/`, `*.class` ni `*.jar`.
