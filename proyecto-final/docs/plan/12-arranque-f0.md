# 12 — Kit de arranque de F0 (poms, config, mapa inicial y primeros issues)

> Todo lo de este documento está pensado para **copiar y pegar el sábado/domingo** y que el lunes nadie esté bloqueado. Ajusten nombres si el equipo decide otros.
> Versiones de dependencias: son las que conozco; **verifíquenlas en Maven Central** el día que lo configuren (ver `09`, paso 1).

## 1. Estructura inicial

```
proyecto-final/
├── pom.xml                       (padre)
├── core/
│   ├── pom.xml
│   └── src/
│       ├── main/java/ve/ucab/crystalheist/{model,map,rules,util}/
│       ├── main/resources/maps/vault01.txt
│       └── test/java/ve/ucab/crystalheist/
├── server/
│   ├── pom.xml
│   └── src/main/java/ve/ucab/crystalheist/server/ServerMain.java
├── client/
│   ├── pom.xml
│   ├── src/main/java/ve/ucab/crystalheist/client/DesktopLauncher.java
│   └── src/main/resources/            (assets del spike)
├── CREDITS.md   AI-LOG.md   README.md
└── docs/{plan,uml}/
```

**Decisión de diseño:** el mapa vive en `core/src/main/resources/maps/` y **no** en la carpeta de assets del cliente, porque el servidor (headless, en el VPS) también tiene que cargarlo. El cliente recibe el identificador del mapa en `MatchStart` y lo carga del mismo `core`.

## 2. `pom.xml` padre

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>

  <groupId>ve.ucab.crystalheist</groupId>
  <artifactId>crystal-heist</artifactId>
  <version>0.1.0-SNAPSHOT</version>
  <packaging>pom</packaging>

  <modules>
    <module>core</module>
    <module>server</module>
    <module>client</module>
  </modules>

  <properties>
    <maven.compiler.release>21</maven.compiler.release>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
    <junit.version>5.10.2</junit.version>
    <gdx.version>1.14.2</gdx.version>
  </properties>

  <dependencyManagement>
    <dependencies>
      <dependency>
        <groupId>org.junit.jupiter</groupId>
        <artifactId>junit-jupiter</artifactId>
        <version>${junit.version}</version>
        <scope>test</scope>
      </dependency>
    </dependencies>
  </dependencyManagement>

  <build>
    <pluginManagement>
      <plugins>
        <plugin>
          <groupId>org.apache.maven.plugins</groupId>
          <artifactId>maven-surefire-plugin</artifactId>
          <version>3.2.5</version>
        </plugin>
        <plugin>
          <groupId>org.apache.maven.plugins</groupId>
          <artifactId>maven-shade-plugin</artifactId>
          <version>3.6.0</version>
        </plugin>
      </plugins>
    </pluginManagement>
  </build>
</project>
```

## 3. `core/pom.xml`

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>ve.ucab.crystalheist</groupId>
    <artifactId>crystal-heist</artifactId>
    <version>0.1.0-SNAPSHOT</version>
  </parent>
  <artifactId>core</artifactId>

  <dependencies>
    <dependency>
      <groupId>org.junit.jupiter</groupId>
      <artifactId>junit-jupiter</artifactId>
    </dependency>
  </dependencies>
</project>
```

> `core` **no** lleva libGDX. Si alguien lo agrega aquí, se rompe la regla de oro 2 (ver `00`).

## 4. `server/pom.xml` (jar ejecutable)

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>ve.ucab.crystalheist</groupId>
    <artifactId>crystal-heist</artifactId>
    <version>0.1.0-SNAPSHOT</version>
  </parent>
  <artifactId>server</artifactId>

  <dependencies>
    <dependency>
      <groupId>ve.ucab.crystalheist</groupId>
      <artifactId>core</artifactId>
      <version>${project.version}</version>
    </dependency>
    <dependency>
      <groupId>org.junit.jupiter</groupId>
      <artifactId>junit-jupiter</artifactId>
    </dependency>
  </dependencies>

  <build>
    <finalName>server</finalName>
    <plugins>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-shade-plugin</artifactId>
        <executions>
          <execution>
            <phase>package</phase>
            <goals><goal>shade</goal></goals>
            <configuration>
              <transformers>
                <transformer implementation="org.apache.maven.plugins.shade.resource.ManifestResourceTransformer">
                  <mainClass>ve.ucab.crystalheist.server.ServerMain</mainClass>
                </transformer>
              </transformers>
            </configuration>
          </execution>
        </executions>
      </plugin>
    </plugins>
  </build>
</project>
```

## 5. `client/pom.xml` (libGDX + jar ejecutable)

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>ve.ucab.crystalheist</groupId>
    <artifactId>crystal-heist</artifactId>
    <version>0.1.0-SNAPSHOT</version>
  </parent>
  <artifactId>client</artifactId>

  <dependencies>
    <dependency>
      <groupId>ve.ucab.crystalheist</groupId>
      <artifactId>core</artifactId>
      <version>${project.version}</version>
    </dependency>
    <dependency>
      <groupId>com.badlogicgames.gdx</groupId>
      <artifactId>gdx</artifactId>
      <version>${gdx.version}</version>
    </dependency>
    <dependency>
      <groupId>com.badlogicgames.gdx</groupId>
      <artifactId>gdx-backend-lwjgl3</artifactId>
      <version>${gdx.version}</version>
    </dependency>
    <dependency>
      <groupId>com.badlogicgames.gdx</groupId>
      <artifactId>gdx-platform</artifactId>
      <version>${gdx.version}</version>
      <classifier>natives-desktop</classifier>
    </dependency>
    <dependency>
      <groupId>org.junit.jupiter</groupId>
      <artifactId>junit-jupiter</artifactId>
    </dependency>
  </dependencies>

  <build>
    <finalName>client</finalName>
    <plugins>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-shade-plugin</artifactId>
        <executions>
          <execution>
            <phase>package</phase>
            <goals><goal>shade</goal></goals>
            <configuration>
              <filters>
                <filter>
                  <artifact>*:*</artifact>
                  <excludes>
                    <exclude>META-INF/*.SF</exclude>
                    <exclude>META-INF/*.DSA</exclude>
                    <exclude>META-INF/*.RSA</exclude>
                  </excludes>
                </filter>
              </filters>
              <transformers>
                <transformer implementation="org.apache.maven.plugins.shade.resource.ManifestResourceTransformer">
                  <mainClass>ve.ucab.crystalheist.client.DesktopLauncher</mainClass>
                </transformer>
              </transformers>
            </configuration>
          </execution>
        </executions>
      </plugin>
    </plugins>
  </build>
</project>
```

> **Prueba obligatoria del spike:** ejecutar `java -jar client/target/client.jar` en una PC **sin IDE**. Si las natives no cargan desde el jar combinado, ese es el primer problema real de libGDX que van a resolver (ver `09`, paso 5).

## 6. Primeras clases (para tener algo que probar el lunes)

### `core/.../rules/GameConfig.java`

Todo número de balance vive aquí (regla de oro 5). Valores de `01`, sección 4.

```java
package ve.ucab.crystalheist.rules;

/** Constantes de balance del juego. Un único lugar para ajustar jugando. */
public final class GameConfig {
    private GameConfig() { }

    // Mundo y tiempo
    public static final int TILE_SIZE = 32;
    public static final int TICK_RATE = 30;
    public static final int SNAPSHOT_RATE = 20;
    public static final int MATCH_SECONDS = 8 * 60;
    public static final int FINAL_COUNTDOWN_SECONDS = 10;
    public static final int CRYSTALS_TO_WIN = 10;

    // Cristales, masa y brillo
    public static final float WEIGHT_COEFFICIENT = 0.15f;
    public static final float GLOW_BASE = 1.5f;
    public static final float GLOW_PER_CRYSTAL = 0.35f;
    public static final float DETECT_BASE = 4.0f;
    public static final float DETECT_PER_CRYSTAL = 0.5f;
    public static final float CRYSTAL_SPAWN_SECONDS = 6f;
    public static final int MAX_LOOSE_CRYSTALS = 8;

    // Respawn y bonus
    public static final float RESPAWN_SECONDS = 5f;
    public static final float SPAWN_INVULNERABLE_SECONDS = 2f;
    public static final float BONUS_DROP_CHANCE = 0.25f;
}
```

### `core/.../model/Vec2.java`

```java
package ve.ucab.crystalheist.model;

/** Vector 2D inmutable en unidades de casilla. */
public record Vec2(float x, float y) {
    public static final Vec2 ZERO = new Vec2(0, 0);

    public Vec2 plus(Vec2 o)   { return new Vec2(x + o.x, y + o.y); }
    public Vec2 minus(Vec2 o)  { return new Vec2(x - o.x, y - o.y); }
    public Vec2 times(float k) { return new Vec2(x * k, y * k); }
    public float length()      { return (float) Math.sqrt(x * x + y * y); }
    public float distanceTo(Vec2 o) { return minus(o).length(); }

    /** Vector de longitud 1 (o cero si es cero): evita que la diagonal sea más rápida. */
    public Vec2 normalized() {
        float len = length();
        return len == 0 ? ZERO : new Vec2(x / len, y / len);
    }
}
```

### Fórmula de peso como primer test (ejemplo)

Una función pura en `Hero` (o una clase `Physics` si prefieren) que ya se puede probar sin mapa ni red:

```java
public static float effectiveSpeed(float baseSpeed, int crystals) {
    return baseSpeed / (1f + GameConfig.WEIGHT_COEFFICIENT * crystals);
}
```

```java
@Test
void tenCrystalsLeaveSpeedAtFortyPercent() {
    assertEquals(4.0f * 0.4f, Hero.effectiveSpeed(4.0f, 10), 1e-4);
}
```

## 7. Mapa inicial `vault01.txt` (31 × 19)

> Actualización (29/11): los mapas se **generan por partida** (ver `14`). `vault01` sigue siendo útil como **mapa de respaldo**, para las primeras semanas (F1) y para las pruebas.

Guardar en `core/src/main/resources/maps/vault01.txt`. Es **simétrico izquierda/derecha** (juego justo para P2 y P3) y **verificado por código**: desde cada spawn se llega a su zona de escape y al Núcleo **sin romper ningún bloque**, así que los bloques son una opción táctica y nunca un candado. También cumple las 8 reglas de `14` §6 (el muro de `(col 15, fila 5)` se añadió el 24/12 para que P1 no quedara a menos distancia del Núcleo que P2/P3 y pasara R3/R4).

```
##############111##############
#..............a..............#
#...+.##...+.#...#.+...##.+...#
#..+..#....+..+.+..+....#..+..#
#.##..+.##..#.....#..##.+..##.#
#.+...+.....#.+#+.#.....+...+.#
#.....#..+...........+..#.....#
#.+...+....###...###....+...+.#
2..........#.......#..........3
2..b...........C...........c..3
2..........#.......#..........3
#.+...+....###...###....+...+.#
#.....#..+...........+..#.....#
#.+...+.....#.+.+.#.....+...+.#
#.##..+.##..#.....#..##.+..##.#
#..+..#....+..+.+..+....#..+..#
#..G+.##...+.#...#.+...##.+G..#
#.............................#
###############################
```

| Símbolo | Significa | Cantidad |
|---|---|---|
| `#` | Muro indestructible | — |
| `+` | Bloque destructible (puede soltar bonus) | 48 |
| `.` | Piso | — |
| `1` `2` `3` | Zona de Escape de P1 (arriba), P2 (izquierda), P3 (derecha) | 3 casillas cada una |
| `a` `b` `c` | Spawn Point de P1, P2, P3 | 1 cada uno |
| `C` | Núcleo de Energía (genera cristales) | 1 |
| `G` | Guardia inicial (los demás aparecen según `01`, 4.5) | 2 |

Notas de diseño:

- Coincide con la imagen del PDF: Z1 arriba, Z2 a la izquierda, Z3 a la derecha y el Núcleo rodeado de muros con cuatro accesos.
- Los dos guardias empiezan en las esquinas inferiores y **patrullan toda la zona baja y los lados**; ajusten las rutas (waypoints) en F3.
- Es un punto de partida. Cámbienlo cuando jueguen: **el mapa es de lo más barato de iterar** y de lo que más cambia la partida.

### Test de integridad del mapa (el primero que conviene escribir)

Que nadie pueda romper el mapa sin darse cuenta. Reglas a probar en `MapLoaderTest`:

```
- Tiene exactamente 31 columnas y 19 filas, y todas las filas miden lo mismo
- Hay exactamente un Núcleo, y un spawn y una zona por jugador
- El borde es todo muro (salvo las zonas de escape)
- Desde cada spawn existe camino (BFS sobre casillas no `#` ni `+`) hasta su zona
- Desde cada spawn existe camino hasta el Núcleo
- El mapa es simétrico izquierda/derecha (salvo `2` y `3`, `b` y `c`)
```

Esta misma comprobación de conectividad es la que usa el servidor para **rechazar un muro artificial del Saboteador** que cierre una ruta (RF-06c, ver `01`, ambigüedad 5).

## 8. Primera tanda de issues (copiar a GitHub, etiqueta `F0`)

| # | Título | Sugerido | Hecho cuando |
|---|---|---|---|
| 1 | Crear estructura Maven multimódulo (`core`, `server`, `client`) | P1 | `mvn -q verify` pasa en las 3 PCs |
| 2 | Configurar CI para `proyecto-final` | P1 | Badge verde en el README |
| 3 | Unificar Java 21 en el padre y en el VPS | P1 | `java -version` coincide o es mayor en el VPS |
| 4 | Spike libGDX: ventana, sprite, teclado, sonido | P3 | Jar corre en las 3 PCs (ver `09`) |
| 5 | Spike de red: servidor TCP con 3 clientes de consola | P1 | Los 3 intercambian texto |
| 6 | Prueba de puertos desde el salón y ping al VPS | quien tenga el VPS | Tabla de `10`, sección 2, rellenada |
| 7 | `GameConfig`, `Vec2`, `Rect`, `Direction` con tests | P2 | Tests verdes |
| 8 | `MapLoader` + `vault01.txt` + tests de integridad | P2 | Los 6 tests de la sección 7 pasan |
| 9 | UML v1: casos de uso y clases del dominio | P2 | `.mmd` en `docs/uml/` |
| 10 | Moodboard, paleta y `CREDITS.md` vacío | P3 | Carpeta `docs/moodboard/` |
| 11 | Repartir roles y capitanes (ver `11`) | Los 3 | Tabla llena en `docs/decisiones.md` |
| 12 | Plantillas de issue y de PR en `.github/` | P2 | Existen y se usan |

## 9. Orden recomendado para el fin de semana (28 y 29/11)

```
Hoy (sábado/domingo)
  1. Los 3: repartir roles (15 min, guía en 11)
  2. P1: crear el repo base con los poms de este documento y subir PR
  3. Quien tenga el VPS: prueba de puertos + ping (lo más urgente: define si el salón sirve)
  4. P3: empezar el spike de libGDX con el jar ejecutable
  5. P2: GameConfig, Vec2, MapLoader y los tests del mapa

Lunes 30/11
  6. Revisión cruzada de PRs en ronda (ver 11)
  7. Reunión de 10 minutos: ¿alguien bloqueado?

Martes 1/12 (8 pm)
  8. Verificación técnica: ¿corre el jar de libGDX en las 3 PCs y pasa el puerto del salón?
```
