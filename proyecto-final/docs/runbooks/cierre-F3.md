# Informe de cierre — F3: Reglas completas (Extracción, guardias, bonus, salas)

Fecha: 27/12/2026. Rama `feat/F3-reglas-completas` (base: cierre de F2).
Alcance: `docs/PROMPT-F3.md` (fases 0-8). DoD final de la fase (plan `03`
línea 120, «el más importante»): *«una partida completa de Extracción con 3
jugadores, guardias, bonus y pantalla de ganador. **Si esto está, el
proyecto ya aprueba.** Todo lo demás sube la nota y la calidad»*.

**Estado: F3 cerrada y verificada en vivo (DoD superado, corrida 3 con
FAIL=0). PARADA OBLIGATORIA del PROMPT hasta el OK; el objetivo permanente
del usuario («todo completo salvo el arte del equipo humano») sigue activo
hacia F4/F5.** Quedan diferidos el cierre de sala inactiva (§4.1) y todo lo
de F4: arte final, audio, efectos, UX, mecánicas M1-M9 (§4.2-4.4).

---

## 1. Qué quedó funcionando y cómo se verificó (cifras reales)

### 1.1 Build, tests y auditoría estática (`scripts/auditar.sh`, EXIT 0)

- `mvn -q verify` → **EXIT 0**, **494 tests, 0 fallos, 0 errores, 0 skipped**:
  - **core: 279** (dominio puro + protocolo, sin libGDX).
  - **server: 60** (salas, game loop, snapshots, integración con sockets).
  - **client: 155** (red/predicción/HUD de `OnlineView`, lógica pura).
  - F2 cerró en 312: **F3 añadió 182 tests**.
- **SpotBugs 4.10.5: 0 bugs** (exclusiones justificadas en `spotbugs-exclude.xml`).
- **gitleaks 8.30.1: 158 commits, 14,04 MB de histórico, 0 fugas** (la clave
  del VPS sólo vive en el servicio systemd; `client.properties` en `.gitignore`).
- **osv-scanner 2.8.1: 0 vulnerabilidades** en dependencias directas. F3 no
  añadió dependencias; las transitivas se auditaron a mano en `cierre-F2.md`.
- **zizmor v1.33.1: sin hallazgos.**
- **Greps de prohibidos conformes:** `Math.random`/`ObjectOutputStream` solo
  en Javadoc; `System.out` solo en `dev/SfxGenerator`; sin `synchronized`
  dentro de `Room`; sin iteración de `HashMap`/`HashSet` sobre estado de
  juego (los 2 candidatos revisados a mano son seguros: `World.java:896`
  itera un `LinkedHashMap` en orden de recogida determinista;
  `RoomManager.java:421` usa `keySet()` solo para `contains`).

### 1.2 Cobertura JaCoCo (medida, por módulo)

| Módulo | F2 | F3 | Nota |
|---|---|---|---|
| `core` | 91,8 % | **93,6 %** (14734/15749) | |
| `server` | 82,9 % | **87,0 %** (4256/4892) | |
| `client` | 39,4 % | **33,1 %** (4673/14118) | Bajó: lo nuevo de F3 en client es render libGDX, no testeable unitariamente; se cubre con recorrido vivo en Xvfb (§1.5) |

### 1.3 Reglas del juego implementadas (por fase, con su RF)

| Fase | Qué | RF |
|---|---|---|
| 1 | Cristales: el Núcleo genera, recogida por colisión, peso → velocidad, halo de brillo; protocolo V4 (`Snapshot` += `crystals[]` + `carried`) | RF-10..13 |
| 2 | Zonas de Escape individuales, depósito, muerte con derrame en el sitio, respawn 5 s + invulnerabilidad 2 s | RF-11, 14..17 |
| 3 | Guardias con **State** (PATROL 2,5 / CHASE 4,0 / SEARCH 3,0 casillas/s), visión (cono 90° × 5 casillas + Bresenham + detección por brillo), daño por contacto, escalado +1/90 s hasta 4, trampa del Saboteador | RF-07..09, 16 |
| 4 | Bonus: drop 25 % de bloques rotos (determinista), 4 efectos (HEALTH +30, BOOSTER 6 s, SUPERCHARGER cooldown 0, CAMOUFLAGE 5 s), niebla de guerra = oscurecimiento simple (decisión 10) | RF-18..20 |
| 5 | `ExtractionVictory`: primero en depositar 10 → cuenta regresiva final de 10 s, robo de la bóveda (1 cristal/2 s), muerte súbita, `MatchEnd` + pantalla de ganador | RF-21, 22 |
| 6 | HUD online: cooldown, cuenta regresiva, niebla, indicadores de alerta de guardia | 3.8 |
| 7 | **Salas múltiples**: protocolo **V5** (`QuickPlay`, `CreateRoom`, `JoinRoom`, `ListRooms`, `RoomList`, `Rematch`; `RoomUpdate` += `visibility`), `RoomManager` multi-sala (online máx. 4; LAN/embebido 1), menú de salas, lobby con código, revancha | 3.12–3.15 |
| 8 | UML v9 (14 diagramas), auditoría, DoD en vivo | — |

**Protocolo:** `VERSION` 3→4 (fases 1-5, sin bump intermedio — decisión
`PROMPT-F3` §4) →**5** (fase 7). `MessageType` 18→**24**, `EventKind` **20**,
`ErrorCode` **10**. Cada mensaje nuevo con su test de ida y vuelta
(`MessageCodecRoundTripTest`); framing `[int longitud][byte tipo][payload]`,
máx. 64 KB, `ObjectOutputStream` prohibido.

### 1.4 UML coherente (commit `4e721f3`)

14 diagramas en `docs/uml/` (6 nuevos: estados de guardia y de héroe, 3
secuencias, clases de red; `02` → v9 con toda la API F3; `03` → v2 con muerte
súbita y revancha), todos exportados a SVG+PNG (mmdc 12.2.0, viewBox
válidos). El límite `maxTextSize` de Mermaid v12 y su solución están
documentados en `docs/uml/README.md`.

### 1.5 Verificación en vivo (recorridos reales en Xvfb, no solo build verde)

Runbooks commitados en `docs/runbooks/`: `demo-f3-fase-2` … `demo-f3-fase-7`
(cada uno con su checkpoint) y **`demo-f3-dod`** (el DoD). La corrida final
del DoD (puerto 5558, sala MGFC):

- Partida de Extracción con **3 jugadores** (2 bots que juegan por socket
  real + cliente gráfico), **guardias=2** en el mundo (HB),
- **46** cristales recogidos, **19** depósitos de bot, **34** eventos
  `CRYSTAL_DEPOSITED`, **4** bonus generados,
- IA de guardias viva: **56** `GUARD_ALERTED`, **38** `GUARD_LOST_TARGET`,
  **112** `HERO_DAMAGED`,
- `MatchEnd` con 3 ids y **ganador** (depositó 10 → cuenta final → victoria),
  pantalla de ganador de Ana verificada por píxeles (título GLOW 89 px +
  OCR «iGANO B!», stats WHITE 392 px, OCR «revancha»),
- 3 corridas con semillas y ganadores distintos (reproducibilidad).

Detalle completo con todos los checks: `checkpoint-F3-fase-8.md`.

---

## 2. Bugs encontrados y corregidos (con su test de regresión)

**De producción** (cada uno con test que lo reproduce en rojo primero):

1. **`MatchSession.toMessage` no mapeaba los eventos de cristal** (fase 1):
   el servidor los generaba pero no los difundía. Test de codec/eventos.
2. **Color del HUD online** (fase 1): `batch.setColor` no afecta a
   `font.draw` (usa `font.setColor`); el texto salía del color equivocado.
3. **Muro invisible en modo online** (fase 3): sin `WallPlaced` el cliente no
   dibujaba el muro del Saboteador (colisionaba pero no se veía).
4. **SpotBugs `EI_EXPOSE_REP` en `Hero`** (fase 4): devolvía referencia
   mutables; corregido con copias defensivas.
5. **El banner de muerte súbita sobrevivía una revancha** (fase 6,
   `a80387d`): el estado del banner no se reseteaba al empezar otra partida.
6. **`GuardSpawner` ofrecía casillas que reventaban el hilo de la sala**
   (fase 7, `cb5fa9a`): casillas no pisables en una de las dos retículas;
   corregido para ambas.

**De runbook/sonda** (calibración, el app estaba bien): regiones de escaneo
fuera de imagen, cámara de observación, keep-alive de bots (EOF en lobby),
umbral OCR del código de sala, umbral del título del ganador (91 px medidos
vs >100 plan), falso positivo `BONUS_CAMOUFLAGE` con los neutros de la
niebla. Lista completa en los checkpoints de cada fase.

---

## 3. Qué debe hacer el usuario (comandos exactos)

1. **Revisar y fusionar la rama** (decisión del usuario, no hecha por la
   IA): `git log main..feat/F3-reglas-completas --oneline` y luego merge o
   PR. La rama está pusheada hasta el commit de este cierre.
2. **VPS antes de cualquier prueba remota** (hallazgo de F2 §4.3): reiniciar
   el servicio para limpiar asientos fantasma: `sudo systemctl restart
   crystalheist`, y después `bash scripts/run-vpscheck.sh`.
3. **Prueba LAN real entre dos laptops** (SIN VERIFICAR desde F2): un equipo
   sirve (`--lan`), el otro se conecta por IP/hotspot. Ojo con el
   aislamiento de clientes del WiFi del salón (`13` §4.5).
4. **Sesiones de playtest de balance** (30 min, 3 integrantes, protocolo
   `16` §3): los números de `GameConfig` sólo se tocan en ellas.
5. **Arte final** (equipo humano): sustituir los placeholders siguiendo
   `06` §7 (un atlas por categoría, `AssetCatalog`, sin tocar la lógica).

---

## 4. Decisiones pendientes (preguntas concretas con recomendación)

1. **Cierre de sala inactiva a 10 min (15 §3)** — diferido de fase 7.
   ¿Lo implemento en F4? **Recomendación: sí** (es pequeño: un temporizador
   en `RoomManager` que cierra salas `OPEN` sin actividad; la sala vacía ya
   cierra a los 10 s, esto cubre la sala con jugador presente pero AFK).
2. **Ampliar `MatchEnd` con más stats (S10 de `07`: muertes, bloques,
   daño)** — es un **cambio de protocolo** (AGENTS.md: preguntar primero).
   **Recomendación: hacerlo en F4 junto con los eventos de M1-M9** (un solo
   bump de versión para todos los cambios de protocolo), o mantener las
   stats actuales (bajas + cristales) si se prefiere mínima churn.
3. **Alcance de M1-M9 (`16`)** — ¿todas tras compuerta arcade, o solo
   M1-M5 (regla de recorte del propio `16` §7)? **Recomendación: sistema
   `Features`/`MatchRules` + M1-M5 + panel `--dev`; M6-M9 solo si sobra
   tiempo real.** Todas con `Features.NONE` por defecto = comportamiento
   exacto del PDF.
4. **Modo Supervivencia (RF-23)** — stretch. **Recomendación: NO en F4**
   (`07` §9: el equipo decidió que el mayor valor son mapas/salas/mecánicas;
   el trigger de `03` pide «rol B con capacidad», que es del equipo humano).
5. **Ambigüedad 1 del enunciado** (robo en la bóveda, `01` §3) — sigue
   pendiente la confirmación de la profesora; la implementación actual
   (robar 1 cristal/2 s de la zona del líder) está documentada en
   `decisiones.md`.

---

## 5. Lo que quedó SIN VERIFICAR (dicho explícitamente)

- **Visuales de guardias y bonus en la pantalla del jugador** (DoD 7a/7b):
  la niebla solo deja ver ~6 casillas alrededor y no entraron a su campo en
  las corridas. Evidencia sólida alternativa: eventos del servidor (checks 2,
  4, 4b del DoD) + tests de dominio. Los signos «!»/«?» de guardia existen
  en código (fase 6) pero no se cazaron en vivo.
- **Banner de muerte súbita en vivo** y **reset de banners/cooldown en
  revancha jugada** (cubiertos por tests de dominio).
- **«Guardia pierde al camuflado» en vivo** (cubierto por test de dominio).
- **LAN real entre dos laptops** (prueba del usuario, §3.3).
- **Cobertura client 33,1 %**: medida y real; el render libGDX no es
  testeable unitariamente y se cubre con recorrido vivo.
- **osv-scanner transitivas**: el enriquecedor no resuelve los `SNAPSHOT`
  del reactor; auditadas a mano en `cierre-F2.md` (F3 no añadió deps).
- **Video de demo de 2 min**: es el DoD de F4, no de F3.

---

## 6. Regla de recorte aplicada (`03` §8)

Nunca se recortó: servidor autoritativo, Extracción completa, 3 clases con
habilidad, guardias con IA y visión, cristales con peso y brillo, bonus,
respawn, muerte súbita, salas múltiples, revancha ni UML coherente.
**Diferido con anotación** (no recortado en silencio): cierre de sala
inactiva 10 min (§4.1). **Movido a F4** (`PROMPT-F3` §7): arte/audio final,
M1-M9, descubrimiento UDP, Supervivencia, playtest de balance, prueba de
carga de 12 clientes, kick del anfitrión y «copiar código».
