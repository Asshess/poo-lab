# UML — Crystal Heist 2D

Diagramas en Mermaid (`.mmd`) + PNG exportado para el informe. Regla del repo:
**un diagrama que no coincide con el código cuenta como bug** — si una PR
cambia una clase pública, actualiza el `.mmd` correspondiente en la misma PR.

## Versiones

| Archivo | Diagrama | Fase |
|---|---|---|
| `01-casos-de-uso.mmd` | Casos de uso (v1; versión final en F5) | F0 |
| `02-clases-dominio-f0.mmd` | Clases del dominio `core` (estado F1 fase 2: combate y habilidades) | F0, se actualiza cada fase |
| `03-spike-f0.mmd` | Infraestructura del spike (server/client, provisional) | F0 |

Faltan (según `docs/plan/02`, sección 7):

- Clases de red/protocolo (`Message`, `Snapshot`) — F2
- Secuencia: disparar / recolectar / depositar — F2/F3
- Estados del guardia — F3
- Colaboración del game loop — F3
- Plantillas de issue y PR — ver issue 12 del doc 12

Exportar PNG para el informe:

```bash
npx @mermaid-js/mermaid-cli -i <archivo>.mmd -o <archivo>.png -b white
```
