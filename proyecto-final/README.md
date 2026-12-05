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

```bash
mvn -q verify                      # compila todo y corre todos los tests
mvn -q clean package               # genera server/target/server.jar y client/target/client.jar
java -jar server/target/server.jar --port 5555
java -jar client/target/client.jar --host localhost --port 5555 --name Ana
```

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
