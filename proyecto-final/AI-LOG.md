# AI-LOG

Registro de uso de IA en código y assets significativos. Una fila por uso:
fecha, herramienta, para qué, qué se usó o modificó, y quién lo revisó.

| Fecha | Herramienta | Para qué | Qué se usó o modificó | Revisó |
|---|---|---|---|---|
| 04/12/2026 | claude-code (OpenCode) | Estructura Maven multimódulo, utilidades `core` (`GameConfig`, `Vec2`, `Rect`, `Direction`), `MapLoader` + `vault01.txt` + tests, spikes de red y libGDX, UML v1, CI | Todo el código de la rama `feat/F0-fundaciones` (F0) | Asshess |
| 04/12/2026 | claude-code (OpenCode) | Moodboard visual `docs/visual/17-moodboard-visual.html` (D1–D6) y prompt de arte `docs/visual/18-prompt-claude-web-arte.md` | Solo documentación visual; el arte final lo produce el chat de Claude Web del usuario | Asshess |
| 10/12/2026 | claude-code (OpenCode) | F1 fase 1 (movimiento y colisión): `Tile`→interfaz con subtipos, `World` (tick, retícula mutable, eventos), jerarquía `GameObject→Entity→Character→Hero` + 3 clases + `HeroFactory`, colisión AABB por eje, `spawnCenter`, UML v2, tests y recorrido vivo sobre `vault01` | Todo el código de `core` de la rama `feat/F1-nucleo-offline` (fase 1), `docs/uml/02-*` y `docs/decisiones.md` | Asshess |
| 10/12/2026 | claude-code (OpenCode) | F1 fase 2 (combate y habilidades): `Projectile` con colisión DDA y perforación, `Shield` (escudo del Tanque), `SpecialAbility` (Strategy) + `PiercingShot`/`TankShield`/`ArtificialWallAbility`, `Cooldown` con reloj del mundo, eventos `HeroDamaged`/`BlockDestroyed`/`AbilityUsed`/`WallRejected`, `World` (reloj, `shoot`, `activateAbility`, BFS de conexión, muros artificiales), `Rect.intersectsSegment`, constantes en `GameConfig`, `AbilityTest` + `ProjectileTest` (15 tests), UML v3 | `core/src/main/.../ability/`, `.../model/{Projectile,Shield}`, `.../event/{HeroDamaged,BlockDestroyed,AbilityUsed,WallRejected}`, ediciones en `World`, `Hero`, subclases, `Character`, `Rect`, `GameConfig`, `WorldMap`; tests en `core/src/test/...`; `docs/uml/02-*` (mmd+png+README), `AI-LOG.md` y `docs/decisiones.md` | Asshess |
