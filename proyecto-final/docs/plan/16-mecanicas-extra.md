# 16 — Mecánicas extra con compuerta "arcade"

> Decisión del equipo (29/11): las mecánicas nuevas **suenan bien, pero solo entran si el juego se sigue sintiendo arcade y divertido**. Este documento define cada mecánica y, sobre todo, **cómo decidir con datos si se queda o se corta**.
> Todas son opcionales respecto al PDF. El Modo Extracción del PDF debe funcionar **idéntico** con todas apagadas.

## 1. Cómo se decide: la prueba arcade

Una mecánica nueva se queda **solo si cumple las 5 condiciones**:

| # | Condición | Cómo se comprueba |
|---|---|---|
| 1 | **Se explica en una frase o con un ícono** | Alguien que no la conoce la entiende leyendo el aviso en pantalla, sin que se la expliquen |
| 2 | **No hay tiempo muerto**: nunca más de ~15 s sin que pase algo | Con cronómetro en un playtest completo |
| 3 | **El primer cristal se agarra en menos de ~20 s** | Cronómetro desde el "¡Ya!" |
| 4 | **Tiene aviso visual y sonoro claro** | Un jugador puede decir "me pasó X porque Y" sin mirar el código |
| 5 | **La partida sigue durando como máximo 8 min** | Duración medida de 3 partidas |

Y una condición de **puntaje de los jugadores** (la rellenan al terminar cada partida, de 1 a 5):

| Pregunta | Se queda si el promedio es |
|---|---|
| "¿Fue divertido?" | 4 o más |
| "¿Entendí qué pasaba?" | 4 o más |
| "¿Me dio ganas de jugar otra?" | 4 o más |

Si falla una condición: se **ajustan los números** una vez; si vuelve a fallar, **se corta** sin drama. Perder una mecánica no es un fracaso: es la prueba funcionando.

> Los umbrales (15 s, 20 s, 4 de 5) son **mi propuesta de partida**, no una regla externa. Cámbienlos si en sus primeras partidas resultan demasiado estrictos o laxos, pero **anoten el cambio** en `docs/decisiones.md`.

## 2. Interruptores (feature flags) para probar con y sin

```java
public record Features(boolean noise, boolean surge, boolean leaderMark,
                       boolean bigCrystal, boolean explosiveBarrels, boolean dash) {
    public static final Features NONE = new Features(false, false, false, false, false, false);
    public static final Features DEFAULT = new Features(true, true, true, false, false, false);
}

public record MatchOptions(Features features, Mutator mutator, MapStyle style, long seed) { }
```

- `MatchOptions` viaja en `MatchStart` (ver `04` y `15`). **El servidor decide**; el cliente solo lo muestra.
- En el código: `if (features.noise()) { … }` en un solo punto de cada mecánica; ninguna mecánica debe estar "regada" por el `World`.
- **Modo pruebas:** si el servidor arranca con `--dev`, el anfitrión ve un panel de interruptores en el lobby. Sin `--dev`, los jugadores solo ven el mutador y el estilo de mapa.
- **Para no multiplicar las pruebas automáticas:** se prueban `Features.NONE`, `Features.DEFAULT` y **cada flag por separado**; no todas las combinaciones.

## 3. Protocolo de playtest A/B (30 a 40 min, los 3 integrantes)

```
Partida 1 (base):        Features.NONE, sin mutador
Partida 2 (ruido+sobrecarga+líder):  Features.DEFAULT
Partida 3 (todo lo disponible):      lo que haya implementado + 1 mutador
Cada uno rellena la tabla de abajo y se anotan frustraciones en voz alta.
```

| Jugador | Partida | Divertido (1-5) | Entendí (1-5) | Otra más (1-5) | Notas |
|---|---|---|---|---|---|
| | | | | | |

Se registran también: duración real, cuántas veces murió cada uno, cuántos cristales se depositaron y si hubo tiempo muerto. Va todo en `docs/playtests.md`.

## 4. Las mecánicas

Tamaños: **S** unas 3 a 4 h, **M** unas 6 a 8 h. Son **estimaciones mías** (incluyen su prueba, no el arte ni el sonido).

### M1 — Ruido (S)

**Idea:** disparar y usar habilidades hace ruido que **atrae a los guardias**. Moverse no. Cada disparo se vuelve una decisión: acabar rápido o pasar en silencio.

| Fuente | Radio de ruido (casillas por camino) |
|---|---|
| Disparo primario | 6 |
| Disparo perforante del Tirador | 9 |
| Embestida del Tanque | 7 |
| Explosión de trampa | 10 |
| Bloque destruido | 5 |
| Escudo, caminar, recoger | 0 |

- **Cómo oye un guardia:** se hace un BFS desde el punto del ruido hasta el radio indicado. Los muros bloquean el sonido, así que un disparo al otro lado de una pared no lo alerta.
- **Qué hace al oír:** pasa a **Búsqueda** hacia ese punto (no a Persecución: tiene que ver al jugador para perseguirlo). Reacciona a un ruido como máximo cada 3 s.
- **Aviso al jugador:** ondas concéntricas tenues en el punto del ruido (las dibuja el cliente a partir del evento `NoiseEmitted`) y un "!" sobre el guardia que lo oyó.
- **Pruebas:** un disparo cerca de un guardia lo lleva a Búsqueda; el mismo disparo detrás de un muro, no; el límite de reacción de 3 s funciona.
- **Mide en el playtest:** ¿la gente deja de disparar por miedo (mala señal: aburrido) o dispara pensando (buena señal)?

### M2 — Sobrecarga del Núcleo (S)

**Idea:** cada tanto el Núcleo "se sobrecarga": ráfaga de cristales y alarma que atrae a los guardias al centro. Rompe el ritmo y fuerza encuentros.

| Parámetro | Valor inicial |
|---|---|
| Primera sobrecarga | a los 60 s |
| Intervalo | cada 75 s |
| Máximo por partida | 4 |
| Aviso previo | 5 s (banner, luz roja pulsante, sirena) |
| Ráfaga | 4 cristales alrededor del Núcleo (no cuentan para el tope de cristales sueltos) |
| Efecto en guardias | todos pasan a Búsqueda hacia el Núcleo |

- **Eventos:** `SurgeWarning(segundos)` y `SurgeFired`.
- **Idea de diseño:** durante el aviso, **elegir ir o no ir** es la decisión. Los que están lejos pueden apostar por la zona del otro lado.
- **Pruebas:** con reloj inyectado, la sobrecarga ocurre en los segundos esperados y nunca más de 4 veces; los cristales de la ráfaga no superan el tope.

### M3 — Mutadores (S cada uno; el sistema, M)

**Idea:** una partida puede traer **un** mutador que cambia números base. Es lo más barato para generar variedad.

| Mutador | Efecto | Cambia en `GameConfig` |
|---|---|---|
| **Ninguno** | Reglas normales | — |
| **Apagón** | El radio de luz de los jugadores baja a 60 %; fuera de él, solo se ven rivales que brillen | `glowRadius` y la capa de oscuridad del cliente |
| **Frenesí** | Cristales cada 3 s, más sueltos a la vez; partida de 6 min | `CRYSTAL_SPAWN_SECONDS = 3`, `MAX_LOOSE = 12`, `MATCH_SECONDS = 360` |
| **Plomo** | El peso pesa 50 % más | `WEIGHT_COEFFICIENT × 1.5` |
| **Oído fino** | Los guardias ven poco pero oyen el doble (con M1 activo) | visión × 0.5, ruido × 2 |
| **Turbo** | Velocidad base +20 % y cooldowns −20 % | multiplicadores |

```java
public enum Mutator {
    NONE(1f, 1f, 1f, 1f), PLOMO(1f, 1.5f, 1f, 1f) /* … */;
    // Modifiers: speedMul, weightMul, cooldownMul, crystalSpawnMul, …
}
public record MatchRules(/* valores finales ya multiplicados */) {
    public static MatchRules of(Mutator m) { /* GameConfig × Modifiers */ }
}
```

- **Diseño:** el `World` **nunca lee `GameConfig` directo para balance**; lee un `MatchRules` ya calculado. Cambiar de mutador es cambiar ese objeto (patrón Strategy).
- **Elección:** el anfitrión lo elige o deja **"Aleatorio"**; el aleatorio debe dar **Ninguno el 40 %** de las veces para que la experiencia base siga siendo la principal.
- Se anuncia con un banner grande al empezar y un ícono pequeño en el HUD.
- **Pruebas:** un test por mutador comprobando el valor final cambiado.

### M4 — Líder marcado (S)

**Idea:** el que va ganando se vuelve el objetivo de los otros dos. Es el contrapeso natural a que el líder se escape.

- **Quién:** el jugador con el mayor **total (depositados + cargados)**, si ese total es **6 o más**.
- **Qué pasa:** los demás ven una **flecha pulsante** en el borde de la pantalla apuntando a él (comparte la lógica del indicador de dirección de `07`, A3) y él ve un ícono de "Marcado".
- **Se cancela** cuando otro lo supera o cuando baja de 6.
- **Mide:** ¿se unen los otros dos contra el líder (arcade y emocionante) o la partida se vuelve una persecución injusta? Si pasa lo segundo, subir el umbral a 8.

### M5 — Cristal mayor (S a M)

**Idea:** en cada sobrecarga aparece **un cristal grande** que vale 3, pesa 3 y brilla como tres. Es la decisión de "me arriesgo o no".

- Cambio en el modelo: `Crystal` gana `kind` (`NORMAL` = 1, `MAYOR` = 3) y `Inventory` cuenta **unidades de peso**:

```java
public int weightUnits() { return items.stream().mapToInt(Crystal::value).sum(); }
```

- La fórmula de `01`, 4.3, pasa a usar **`weightUnits()` en lugar del número de cristales** (con `Features.bigCrystal` apagado, son iguales).
- Se derrama al morir como cualquier otro; se deposita sumando 3.
- **Riesgo:** puede hacer ganar de golpe. Si el playtest lo muestra, bajar su valor a 2.

### M6 — Barriles explosivos (M)

**Idea:** un tipo de bloque (`B`) que, al romperse, explota: **30 de daño** en radio 1.5 y rompe los bloques vecinos, que pueden ser otros barriles (cadena con 0.2 s de retraso para que se vea).

- Es una subclase más de `Tile` (`ExplosiveBarrel`) con `onHit` propio: buen ejemplo de **polimorfismo** para el informe.
- El generador (ver `14`) convierte 2 a 4 bloques en barriles (con su espejo) y **no cambia ninguna regla de validación**, porque para el camino cuentan como bloques.
- Hace ruido al explotar (M1, radio 10) y daña al que esté cerca, **incluido quien disparó**.
- **No está probado en el prototipo** del generador: es un cambio de carácter en la celda, pero hay que añadir su test.

### M7 — Guardias con variedad (M a L)

| Guardia | Rasgos | Fase en la partida |
|---|---|---|
| **Sabueso** | Muy rápido (5.0), **no ve**, detecta por ruido y por brillo con radio ×1.5; poco HP (40), daño 15 | Aparece pasados los 3 min |
| **Cámara** (opcional) | Fija en un muro, cono de 120° y 7 casillas que gira; al detectar, alerta a los 2 guardias más cercanos | Desde el inicio |

- Reutiliza el patrón State de `05`; el Sabueso es otra subclase de `Guard` con un `VisionSensor` distinto (polimorfismo y herencia).
- La Cámara exige que el generador sepa colocarlas en muros; por eso va **al final** de la lista.

### M8 — Cierre de partida: premios y rango (S a M)

- **Premios**: el servidor calcula estadísticas y asigna un título a cada jugador, uno por jugador, eligiendo la categoría donde más destaca:

| Título | Estadística |
|---|---|
| El Codicioso | Más unidades de peso cargadas a la vez |
| El Fantasma | Más tiempo con Camuflaje o sin ser detectado |
| El Demoledor | Más bloques destruidos |
| El Artificiero | Más daño con trampas y barriles |
| El Cebo | Más guardias atraídos hacia él |
| El Superviviente | Menos muertes |

- **Rango local:** el cliente guarda `profile.json` (partidas, victorias, cristales depositados) y muestra un nivel con nombre (Ratero → Carterista → Atracador → Cerebro). **Es local y editable a mano**, solo para el gusto de jugar; no hay cuentas ni servidor de perfiles.
- Revancha con un clic (ver `15`).
- **Por qué importa:** es lo que hace que alguien diga "una más". Las estadísticas ya estaban en `07` (S10).

### M9 — Esquiva (S, experimental)

- Tecla Shift: un salto corto de **2.5 casillas en 0.15 s**, cooldown de 4 s, y **más corto cuanto más peso lleves** (multiplica por el factor de velocidad).
- Sin invulnerabilidad al principio. **El Tanque no la tiene** (su embestida es su versión).
- **Mide:** ¿se siente bien en movimiento o hace que escapar de los guardias sea trivial? Si es lo segundo, subir el cooldown a 6 s o cortarla.

## 5. Ajustes de reglas base a probar (no son mecánicas nuevas)

| Tema | Hoy | Para probar | Por qué |
|---|---|---|---|
| Velocidad con peso | `1 / (1 + 0.15·n)`: con 5 → 57 %, con 10 → 40 % | `0.10`: con 5 → 67 %, con 10 → 50 % | A 40 % puede sentirse como caminar en pantano |
| Propulsor | Mitiga el peso **y** da +25 % de velocidad | Quitar el +25 % | El PDF solo pide mitigar la penalización de peso |
| Robo en la bóveda de la cuenta final | Propuesta mía (ver `01`, ambigüedad 1) | Confirmar con la profesora antes de pulirla | Es lo más difícil de explicar de la partida |

Los porcentajes de la tabla son aritmética exacta de la fórmula (por ejemplo, 1 / (1 + 0.15·10) = 0.4). Si el coeficiente cambia, cambia en `GameConfig` y en `01`, 4.3.

## 6. Eventos nuevos (agregar a `02`, sección 6)

```
NoiseEmitted(posición, radio, fuente)
SurgeWarning(segundosRestantes), SurgeFired
LeaderMarked(heroId), LeaderCleared
BarrelExploded(col, fila)
DashUsed(heroId)
AwardsComputed(listaDePremios)
```

El cliente convierte cada uno en sonido y efecto, igual que el resto (ver `07`).

## 7. Calendario realista

F4 dura 3 días (13 a 15/12) y es también el día de arte y sonido, así que **no caben todas**. Orden sugerido, con una **línea de corte el 12/12**:

| Prioridad | Mecánica | Quién | Tamaño | Condición | Estado |
|---|---|---|---|---|---|
| 1 | **M3 Mutadores** (sistema + 3 mutadores) | P1 | M | F3 terminada | ✅ F4 5a/5b |
| 2 | **M1 Ruido** | P2 | S | F3 terminada | ✅ F4 fase 6 |
| 3 | **M2 Sobrecarga** | P2 | S | F3 terminada | ✅ F4 fase 6 |
| 4 | **M4 Líder marcado** | P1 | S | F3 terminada | ✅ F4 fase 7 |
| 5 | **M8 Cierre de partida** | P1 + P3 | S a M | F3 terminada | ✅ F4 fase 8 (premios on en DEFAULT) |
| 6 | M5 Cristal mayor | P2 | S a M | Solo si 1 a 5 pasaron la prueba arcade | ✅ F4 fase 7 (flag apagado en DEFAULT hasta playtest) |
| 7 | M6 Barriles | P2 | M | Idem | ✅ F4 fase 9 (flag apagado en DEFAULT hasta playtest) |
| 8 | M9 Esquiva | P2 | S | Idem | ✅ F4 fase 8 (flag apagado en DEFAULT hasta playtest) |
| 9 | M7 Guardias con variedad | P2 | M a L | Solo si sobra tiempo real | ✅ F4 fase 9 (flag apagado en DEFAULT hasta playtest; cámara incluida) |

- **Si F3 termina después del 12/12**, se cortan de la 6 a la 9 sin discutirlo, y se hacen solo 1 a 5 (o menos).
- **Compuerta de calidad:** el 14/12 se hace el playtest A/B del punto 3. Lo que no pase, se apaga con su flag **sin borrar el código**, y se anota en `docs/decisiones.md`.
- El arte y el sonido de cada mecánica (ondas del ruido, banner de sobrecarga, ícono de mutador) los lleva P3 dentro de F4, con **placeholders** primero (ver `06`).

## 8. Qué no se hace (a propósito)

- Cuentas, base de datos o progreso guardado en el servidor.
- Chat abierto.
- Variedad de armas o de loot.
- Más de 3 clases.
- Mecánicas que **dependan de otra mecánica nueva** para tener sentido (por ejemplo, un mutador que solo funciona con M7).

## 9. Checklist

- [ ] `Features` y `MatchOptions` existen; el servidor decide y el cliente solo los muestra
- [ ] El `World` lee un `MatchRules` calculado, no `GameConfig` directo, para valores de balance
- [ ] Con `Features.NONE` y mutador Ninguno, el juego es **idéntico** al del PDF (prueba automática)
- [ ] Cada mecánica con su evento, su aviso visual y su sonido
- [ ] Tabla de playtest A/B rellenada el 14/12 en `docs/playtests.md`
- [ ] Decisión escrita (se queda / se ajusta / se corta) por mecánica en `docs/decisiones.md`
- [ ] UML: `Features`, `MatchOptions`, `Mutator`, `MatchRules` y los nuevos eventos
