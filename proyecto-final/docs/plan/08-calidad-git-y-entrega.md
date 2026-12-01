# 08 — Calidad, Git y entrega

## 1. Flujo de Git (igual al que ya usan en el repo)

Del `README` del repo `poo-lab`: `main` estable, ramas cortas, PR, commits `tipo(área): qué cambió`, tags por entrega y sin versionar `target/`, `build/`, `.class` ni `.jar`.

### Ramas

```
main                      ← siempre compila y pasa los tests
feat/F1-hero-movement     ← una rama por tarea del plan
fix/guard-corner-stuck
docs/uml-secuencia
```

### Convención de commits

```
feat(core): agregar Hero y HeroFactory
fix(server): evitar doble depósito de cristales
test(ai): cubrir PathFinder con muro artificial
docs(uml): diagrama de estados del guardia
refactor(net): extraer MessageCodec
chore(ci): ejecutar mvn verify en cada PR
```

### Pasos de cada tarea (copiar y pegar)

```
git switch main
git pull
git switch -c feat/F2-snapshot-codec
# ... trabajar ...
mvn -q verify
git add -A
git commit -m "feat(net): codificar Snapshot en binario"
git push -u origin feat/F2-snapshot-codec
# abrir Pull Request, pedir revisión a otra persona
```

### Reglas de PR

1. Menos de ~400 líneas cuando sea posible.
2. `mvn verify` en verde (CI).
3. **Una persona distinta** revisa; revisa lógica, no solo estilo.
4. Si cambia una clase pública, el PR actualiza el UML.
5. Se hace *squash merge* con un mensaje claro.
6. Nunca se commitea directo a `main`.

### Tags de entrega

```
git tag proyecto-final/v0.1   # fin de F1
git tag proyecto-final/v0.2   # fin de F2
git tag proyecto-final/v0.3   # fin de F3 (obligatorio completo)
git tag proyecto-final/v1.0   # entrega
git push --tags
```

## 2. Estrategia de pruebas

| Capa | Herramienta | Qué probar | Dueño |
|---|---|---|---|
| Unitarias del dominio | JUnit 5 (como en `teatro`) | Fórmulas, cooldowns, daño, A\*, visión, bonus, inventario | A y B |
| Protocolo | JUnit 5 | Ida y vuelta de cada `Message`, mensajes corruptos | A |
| Integración | JUnit 5 + sockets reales | 3 clientes falsos juegan una partida completa | A y D |
| Reglas de victoria | JUnit 5 | Secuencia de la cuenta regresiva y robo de bóveda | B |
| Humo (smoke) | Script | El servidor arranca y acepta 3 clientes | D |
| Manual | Guion de playtest | Jugabilidad, "feel", legibilidad | Todos |

### Reglas para que las pruebas sean fáciles
- `World.tick(dt)` es **determinista** con `Rng` de semilla fija: mismo input = mismo resultado.
- El reloj se inyecta; nada de `Thread.sleep` en tests del dominio.
- Los tests viven en `core/src/test/java` y no dependen de libGDX.

### Lista mínima de tests (target: 50+)

```
Vec2, Rect y colisión AABB (5)
Tiles y mapa (4)
Hero: movimiento, daño, muerte, respawn, invulnerabilidad (8)
Habilidades: una por clase + cooldown + Supercargador (6)
Cristales: generación, recoger, peso, brillo, derrame, depósito (8)
Bonus: 4 bonus con duración y expiración (6)
Guardias: A*, visión, transición de estados, camuflaje (8)
Victoria: extracción completa, cancelación, tiempo agotado (5)
Protocolo: codec de cada mensaje (8)
Integración: partida completa en red local (1–2)
```

### Cobertura
Meta realista: **60–70 %** en `core`. No perseguir 100 %.

## 3. Estándar de código (para que se vea profesional)

- Nombres en inglés para clases y métodos del código; comentarios y documentos en español (o todo en un idioma, pero **consistente**).
- Una clase = una responsabilidad. Métodos de menos de ~30 líneas.
- **Javadoc** en clases públicas y métodos de la API del `core`.
- Sin números mágicos: todo en `GameConfig`.
- Campos `private`; getters solo si hacen falta; objetos inmutables cuando se pueda (`record` para mensajes y eventos).
- Sin `System.out.println` en producción: usar `java.util.logging` o SLF4J simple.
- `.editorconfig` ya existe en el repo: respetarlo.

## 4. Documentación que se entrega

| Documento | Contenido |
|---|---|
| `README.md` | Qué es, captura/GIF, requisitos, cómo compilar y jugar (3–5 comandos), controles, integrantes, créditos |
| `docs/informe.md` | Problema, diseño, decisiones, UML, pilares de POO (tabla del `02`), pruebas, uso de IA, limitaciones, trabajo futuro |
| `docs/uml/` | Diagramas fuente + PNG |
| `CREDITS.md` | Cada asset con licencia |
| `AI-LOG.md` | Uso de IA |
| `docs/decisiones.md` | Registro corto de decisiones (libGDX sí/no, protocolo, interpretación de la victoria) |
| `docs/playtests.md` | Notas de playtests y cambios de balance |

### Esquema del README (copiar)

```
# Crystal Heist 2D
GIF de 10 s del juego.

## Requisitos
JDK ..., Maven ...

## Compilar
mvn clean package

## Jugar (LAN)
1. Servidor:  java -jar server/target/server.jar --port 5555
2. Clientes:  java -jar client/target/client.jar --host IP --port 5555 --name TuNombre

## Controles
WASD mover · J disparar · K habilidad · Esc pausa

## Equipo
Nombre – rol

## Créditos
Ver CREDITS.md
```

## 5. Integración continua

Reutilicen el flujo de `.github/workflows/ci.yml` de los otros proyectos del repo y agreguen un job para `proyecto-final` con `mvn -q verify`. Que falle el PR si algo no compila.

## 6. Empaquetado

- `server.jar` y `client.jar` ejecutables (plugin `maven-shade-plugin` o `maven-assembly-plugin`).
- Si usan libGDX: las **natives** deben ir dentro del jar del cliente.
- Un script `run-demo.bat` / `run-demo.sh` que levante servidor + 3 clientes para probar rápido.

```
# run-demo.sh (referencia)
java -jar server/target/server.jar --port 5555 &
sleep 2
java -jar client/target/client.jar --host localhost --port 5555 --name Vex &
java -jar client/target/client.jar --host localhost --port 5555 --name Moloch &
java -jar client/target/client.jar --host localhost --port 5555 --name Pixel &
```

- **Probar el jar en una PC limpia** (sin IDE, sin Maven) el 17/12.

## 7. Guion de demo (5–7 minutos)

| Min | Qué se muestra | Quién habla |
|---|---|---|
| 0:00 | Qué es el juego y objetivo (30 s) | D |
| 0:30 | Arquitectura cliente-servidor y diagrama de despliegue (45 s) | A |
| 1:15 | Lobby: 3 clientes eligen clase distinta, modo Extracción | C |
| 2:00 | Partida en vivo: mover, romper bloques, habilidades de las 3 clases | B |
| 3:00 | Cristales, peso/brillo, guardias detectando y persiguiendo | B |
| 4:00 | Bonus, muerte, derrame y reaparición | C |
| 4:30 | Cuenta regresiva final y victoria | A |
| 5:15 | UML clave y pilares de POO sobre el código real | D |
| 6:15 | Uso de IA, assets y créditos; qué sigue | D |
| 6:45 | Preguntas | Todos |

**Plan B de demo:** video grabado de una partida completa + modo "3 ventanas en una PC". Llevar el repo clonado y los jars en un pendrive.

## 8. Checklist final de entrega (19 puntos)

- [ ] Modo Extracción completo y jugable con 3 clientes
- [ ] 3 clases con habilidad polimórfica y cooldown
- [ ] Guardias con A\*, Patrulla/Persecución (y Búsqueda)
- [ ] Cristales con peso, brillo y derrame al morir
- [ ] 4 bonus funcionando y revelados al romper bloques
- [ ] Respawn de 5 s
- [ ] HP con barra sobre el avatar y en la UI
- [ ] Niebla de guerra y Camuflaje coherentes
- [ ] Servidor autoritativo (revisado)
- [ ] Tests en verde, CI en verde
- [ ] UML: casos de uso, clases, secuencia, estados, despliegue, coherentes con el código
- [ ] Informe con pilares de POO justificados
- [ ] README ejecutable por un tercero
- [ ] `CREDITS.md` completo, sin assets de licencia dudosa
- [ ] `AI-LOG.md` actualizado
- [ ] Tag `proyecto-final/v1.0`
- [ ] Jars probados en PC limpia
- [ ] Video de respaldo guardado
- [ ] Ensayo de demo hecho al menos una vez

## 9. Retrospectiva (15 min el 18/12 o después)

Qué salió bien, qué cambiaríamos, qué aprendimos de red, de POO y de trabajar con IA. Se puede pegar en `docs/informe.md` como cierre; muestra madurez de equipo.
