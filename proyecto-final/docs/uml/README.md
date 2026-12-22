# UML — Crystal Heist 2D

Diagramas en Mermaid (`.mmd`) + PNG exportado para el informe. Regla del repo:
**un diagrama que no coincide con el código cuenta como bug** — si una PR
cambia una clase pública, actualiza el `.mmd` correspondiente en la misma PR.

## Versiones

| Archivo | Diagrama | Fase |
|---|---|---|
| `01-casos-de-uso.mmd` | Casos de uso (v1; versión final en F5) | F0 |
| `02-clases-dominio-f0.mmd` | Clases del dominio `core` **+ capa cliente modo solo** (v4, estado F1 fase 4: `LocalSession`, `GameView`, `InputState`, `CameraController`, SFX) | F0, se actualiza cada fase |
| `03-spike-f0.mmd` | Infraestructura del spike (server/client, provisional) | F0 |
| `04-secuencia-tick.mmd` | Secuencia de un fotograma del modo solo: input → `LocalSession.advance` → `World.tick` → eventos → render (un solo hilo) | F1 |

Faltan (según `docs/plan/02`, sección 7):

- Clases de red/protocolo (`Message`, `Snapshot`) — F2
- Secuencia: disparar / recolectar / depositar — F2/F3
- Estados del guardia — F3
- Colaboración del game loop (servidor, un hilo por sala) — F2/F3
- Plantillas de issue y PR — ver issue 12 del doc 12

## Cómo exportar los PNG

El `mmdc` del sistema usa el Chromium de la caché de Puppeteer. El fichero
`-p` se asigna **plano** sobre `LaunchOptions` (no anidado bajo `puppeteer`),
y en este sandbox hace falta `--no-sandbox`:

```bash
# /tmp/opencode/mmdc-config.json
# { "args": ["--no-sandbox", "--disable-setuid-sandbox", "--disable-dev-shm-usage"] }
mmdc -i <archivo>.mmd -o <archivo>.png -p /tmp/opencode/mmdc-config.json
```
