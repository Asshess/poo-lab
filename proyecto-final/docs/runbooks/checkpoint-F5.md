# Checkpoint F5 — Endurecer y entregar (caza de bugs, UML final, informe, README)

**Fecha:** 30/12/2026 · **Rama:** `feat/F3-reglas-completas` (worktree
`~/Projects/Uni/POO_lab-F2/proyecto-final`) · **DoD de F5 (plan `03`):**
«alguien que no escribió el código clona el repo y juega siguiendo solo el
README».

## Qué es esta fase

F5 no añade features: **endurece y prepara la entrega**. Tras el cierre de F4
(F4 completa, fases 0-10) y la decisión del usuario del 29/12 (RF-23
Supervivencia diferida; F5 aprobado completo), esta fase hace:

1. **Caza de bugs** (barrido dirigido sobre producción, sin tocar `target/`,
   `docs/runbooks/` ni tests).
2. **UML final**: casos de uso v2, nuevo diagrama de actividad, `02` a v18 y
   plantillas de issue/PR — cierra la lista «Faltan» de `docs/uml/README.md`.
3. **Informe** (`docs/informe.md`) con los pilares de POO justificados sobre el
   código real.
4. **README ejecutable por un tercero** (los 3 modos + controles + flags).
5. **Auditoría** endurecida (`mvn clean verify`).

## Qué se construyó / cambió

### Caza de bugs (hallazgos y arreglo)

Barrido de lectura sobre `core/src/main`, `server/src/main`, `client/src/main`
en 8 categorías (TODO sin issue, `System.out` en producción, catches vacíos,
código muerto, `Random` sin semilla, `ObjectOutputStream`, números mágicos,
`synchronized` en `Room`/`World`). Resultado:

- **Determinismo (regla 4) — hallazgo real:** `GameServer` usaba
  `new Random()` suelto en su constructor de 2 args; de ahí salen el **código
  de sala** y las **semillas de partida** (`RoomManager`/`Room.nextMatchSeed`),
  así que la geometría real no era reproducible. **Fix:** el constructor de 2
  args siembra con `System.nanoTime()` (siempre hay fuente inyectada) y
  `ServerMain` acepta **`--seed SEMILLA`** para partidas reproducibles; los
  tests deterministas siguen inyectando su `Random`. **Test de regresión:**
  `GameServerTest` (2 casos: misma semilla → mismo código; semillas distintas →
  códigos distintos). Rojo demostrado: el 2.º caso falla si la fuente vuelve a
  ser fija/no inyectada.
- **Números de balance (regla 3):** `Camera.ALERT_LIMIT = 2` (constante suelta
  en la clase de gameplay) → **`GameConfig.CAMERA_ALERT_LIMIT`**.
- **Código muerto:** se retiró `MatchOptions` (record de `rules` diseñado en F4
  5a pero **nunca cableado** — el protocolo viaja con `SetMatchOptions` y
  `MatchStart`/`RoomUpdate` llevan features/mutador/estilo por separado) y
  `RoomManager.liveConnections()` (duplicado exacto de `playersConnected()`).
  **Se conservan** los accessors de estado del dominio (`Hero.dashSecondsLeft`,
  `Projectile.ownerId`, `Shield.absorbCapacity/absorbLeft/secondsLeft`,
  `ClientSession.isOpen`): son la lado de lectura de la API pública documentada
  en el UML (encapsulamiento) y borrarlos en code freeze sería churn sin
  beneficio; se justifican en `decisiones.md`.
- **Limpio (sin hallazgos):** TODO/FIXME sin issue, `System.out`/
  `printStackTrace` en producción (solo `dev/SfxGenerator`, autorizada),
  `catch` vacíos que traguen excepciones, `ObjectOutputStream` (solo en Javadoc
  prohibitivo), `synchronized` dentro de `Room`/`World`.

### Auditoría endurecida

`scripts/auditar.sh`: `mvn -q verify` → **`mvn -q clean verify`**. Motivo: un
`verify` incremental sobre bytecode rancio de otro módulo reportó un
`IL_INFINITE_LOOP` **falso** en `GameLoop.advance` (el `core` recompilado no se
había reanalizado; tras `clean` el hallazgo desaparece). Una auditoría contra
clases rancio no es una auditoría.

### UML final (cierra la lista «Faltan» de `docs/uml/README.md`)

- **`01-casos-de-uso` v2 (final):** v1 del núcleo del Extracción + los modos de
  entrada (solo, alojar, descubrimiento LAN), ajustes, mutador, esquiva (M9) y
  cierre de partida (premios/rango M8 y revancha).
- **`15-actividad-partida` (nuevo):** flujo completo de una partida de
  Extracción — lobby → cuenta 3-2-1 → `MatchStart` → bucle de ticks (servidor
  autoritativo) → cuenta final con robo / límite de 8 min con muerte súbita →
  `MatchEnd` + premios → revancha. Fiel a `Room` y `ExtractionVictory`.
- **`02-clases-dominio-f0` v18:** sin `MatchOptions`/`liveConnections` + nota
  F5 (GameServer siembra su Random, `--seed`, `CAMERA_ALERT_LIMIT`).
- **Plantillas de issue y PR** en `.github/` (issue 12 del doc `12`).
- `docs/uml/README.md` actualizado; los 3 diagramas re-exportados SVG+PNG.

### Informe y README

- **`docs/informe.md`** (nuevo): problema, diseño, decisiones, UML, **pilares
  de POO justificados sobre el código real** (tabla del doc `02` §4 verificada
  contra las clases), pruebas, uso de IA, limitaciones y trabajo futuro.
- **`README.md`**: los 3 modos de juego paso a paso (solo / alojar+conectar /
  servidor dedicado), controles, flags del servidor (`--dev`, `--seed`),
  `client.properties.example` y referencia al VPS. Verificado contra
  `LauncherConfig`/`MainView` (los flags existen y se consumen).

## Resultados

### Build y tests (`mvn clean verify`, EXIT 0)

- **792 tests, 0 fallos, 0 errores**: core **400**, server **76** (+2
  `GameServerTest`), client **316**.
- **SpotBugs 4.10.5: 0 bugs** (tras `clean verify`).
- **Cobertura JaCoCo**: core **94,2 %**, server **85,2 %**, client **37,2 %**.
- `mvn -q clean verify` desde un clon limpio (`/tmp/opencode/f5-pc-limpia`):
  `PACKAGE_EXIT=0`, `server.jar` (310 KB) y `client.jar` (16,5 MB) generados;
  el servidor arranca y escucha (`--port 5577`).

### UML

16 diagramas en `docs/uml/`, todos exportados SVG+PNG, coherentes con el código.

## Bugs encontrados (cada uno con su prueba)

1. **`GameServer` con `new Random()` suelto** (determinismo, regla 4): el
   código de sala y las semillas de partida no eran reproducibles. Fix +
   `GameServerTest` (2 casos, uno de regresión).
2. **`Camera.ALERT_LIMIT` fuera de `GameConfig`** (regla 3): número de balance
   en la clase de gameplay. Movido a `GameConfig.CAMERA_ALERT_LIMIT`.
3. **Auditoría contra bytecode rancio** (`IL_INFINITE_LOOP` falso en
   `GameLoop.advance`): `auditar.sh` ahora hace `clean verify`.

## SIN VERIFICAR

- **LAN real entre dos laptops** y **fantasmas Tailscale** en el VPS (requieren
  hardware/red del equipo).
- **Jars en una PC limpia** (sin IDE, sin Maven): la compilación desde cero del
  clon y el arranque del servidor con `--seed` se probaron en
  `/tmp/opencode/f5-pc-limpia`; la prueba completa con cliente gráfico en una PC
  sin toolchain la hace el equipo (checklist `08` §8).
- Heredados de fases previas (visuales bajo niebla, audibilidad, cobertura del
  cliente ~37 %, transitivas de osv-scanner, etc. — lista completa en
  `cierre-F4.md` §5).

## Pendientes (del encargo global, no de esta fase)

- **Merge a `main` + tag `proyecto-final/v1.0`**: hecho en este commit (el
  usuario aprobó F5 completo). La rama de trabajo queda fusionada.
- Arte final del equipo humano (placeholders → `AssetCatalog`, doc `06` §7).
- Playtest A/B de balance (compuerta arcade, doc `16` §3).

## Verificación manual (para el usuario)

Nada pendiente de esta fase más allá de lo anterior. La verificación
automática (`mvn clean verify`, auditoría) y los runbooks de F4 están verdes.