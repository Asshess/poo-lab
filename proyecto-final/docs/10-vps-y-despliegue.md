# 10 — Servidor en VPS, firewall del salón y plan de contingencia

> Decisión del equipo (28/11): el servidor del juego corre en un **VPS propio** para esquivar el firewall del salón. Es buena idea, pero **mueve el problema** en vez de eliminarlo. Este documento lo cubre completo.

## 1. Qué mejora y qué riesgos nuevos aparecen

| Con VPS | Riesgo nuevo | Qué hacer |
|---|---|---|
| Nadie depende de la LAN del salón ni de abrir puertos entrantes | **El firewall saliente del salón** puede bloquear el puerto del juego (las redes restrictivas suelen dejar pasar solo 80 y 443, a veces 53) | Probar **esta semana** (sección 2) y elegir puerto en consecuencia |
| Un solo servidor estable para los 3 clientes | **Latencia de internet** (decenas de ms, a veces más) | Predicción en cliente + buffer de interpolación ajustable (sección 5) |
| El profe puede jugar desde cualquier PC | **Si el VPS o internet fallan durante la evaluación, el proyecto "no corre"** | Modo local y servidor embebido como respaldo (sección 6) |
| Despliegue repetible | IP pública expuesta en un repo público | Usar nombre de host, exponer solo el puerto del juego (sección 7) |

## 2. Prueba #1 (antes de escribir más código): ¿qué puerto pasa en el salón?

Objetivo: saber **qué puertos TCP salientes deja pasar la red del salón**. Se hace en 10 minutos con un VPS y una laptop en el salón.

### En el VPS: abrir y escuchar en un puerto de prueba

```
# ver qué ocupa ya los puertos 80, 443 y 5555
sudo ss -tlnp | grep -E ':(80|443|5555)\b'

# abrir el puerto en el firewall
sudo ufw allow 5555/tcp

# escuchar (Ctrl+C para terminar)
nc -l 5555
```

Repetir con otros puertos libres (por ejemplo 80 o 443 si nada los usa; para puertos menores a 1024 hace falta `sudo nc -l 80`).

### Desde la red del salón (o desde la red desde donde se vaya a probar)

```
# Windows (PowerShell)
Test-NetConnection IP_O_NOMBRE_DEL_VPS -Port 5555

# Linux / macOS
nc -vz IP_O_NOMBRE_DEL_VPS 5555
```

Anotar el resultado en una tabla:

| Puerto | ¿Pasa desde el salón? | Observación |
|---|---|---|
| 5555 | | |
| 8080 | | |
| 80 | | |
| 443 | | |

**Regla de decisión:** el juego usa el **primer puerto de la tabla que pase**. El puerto debe ser configurable (`--port`) tanto en servidor como en cliente.

> Si en el VPS ya hay otro servicio en 80 o 443 (un proxy, SSH detrás de un multiplexor, una web), no lo toquen sin pensar: elijan otro puerto que pase o liberen uno que no usen.

### Alternativas si ningún puerto pasa
1. **Hotspot del teléfono** de un integrante para los 3 clientes (internet móvil no tiene ese firewall).
2. **Pedir a la profesora/IT** abrir el puerto el día de la prueba (con aviso previo).
3. **Modo local** (sección 6): servidor y 3 clientes en una misma PC, o servidor embebido en una laptop con los demás por LAN.

## 3. Diagrama de despliegue (para el UML)

```mermaid
flowchart LR
  subgraph Salon[Salón de clase]
    C1[Cliente P1]
    C2[Cliente P2]
    C3[Cliente P3]
  end
  FW{{Firewall del salón}}
  subgraph VPS[VPS Ubuntu]
    UFW{{ufw: solo puerto del juego}}
    S[server.jar headless<br/>systemd]
  end
  C1 --> FW
  C2 --> FW
  C3 --> FW
  FW -- TCP puerto del juego --> UFW --> S
```

## 4. Instalar y dejar corriendo el servidor (paso a paso)

### 4.1 Unificar la versión de Java (hacerlo en F0)

El `README` del repo menciona JDK 26/27, pero para `proyecto-final` conviene un **LTS** (por ejemplo Java 21): es más fácil de instalar en el VPS y es más seguro para libGDX. En el `pom.xml` padre:

```xml
<properties>
  <maven.compiler.release>21</maven.compiler.release>
</properties>
```

> Confirmen que la profesora no exige una versión concreta. En el VPS revisen con `apt search openjdk` qué paquetes hay y que el JRE instalado sea **igual o más nuevo** que el `release` con que compilaron.

### 4.2 Preparar el VPS

```
# JRE sin interfaz gráfica (ajusten el número a la versión que compilaron)
sudo apt update
sudo apt install openjdk-21-jre-headless

# usuario del sistema sin shell, solo para el juego
sudo useradd --system --home /opt/crystalheist --shell /usr/sbin/nologin crystal
sudo mkdir -p /opt/crystalheist
sudo chown crystal:crystal /opt/crystalheist
```

### 4.3 Subir el jar

```
# desde su PC, en la raíz del proyecto
mvn -q clean package
scp server/target/server.jar USUARIO@HOST_DEL_VPS:/tmp/server.jar

# en el VPS
sudo mv /tmp/server.jar /opt/crystalheist/server.jar
sudo chown crystal:crystal /opt/crystalheist/server.jar
```

### 4.4 Servicio systemd

Archivo `/etc/systemd/system/crystalheist.service`:

```
[Unit]
Description=Crystal Heist 2D game server
After=network-online.target
Wants=network-online.target

[Service]
User=crystal
WorkingDirectory=/opt/crystalheist
ExecStart=/usr/bin/java -Xms128m -Xmx256m -jar /opt/crystalheist/server.jar --port 5555 --password CAMBIAME
Restart=on-failure
RestartSec=3

# endurecimiento básico
NoNewPrivileges=true
PrivateTmp=true
ProtectSystem=strict
ProtectHome=true
# solo si usan un puerto menor a 1024 (80 o 443):
# AmbientCapabilities=CAP_NET_BIND_SERVICE

[Install]
WantedBy=multi-user.target
```

```
sudo systemctl daemon-reload
sudo systemctl enable --now crystalheist
sudo systemctl status crystalheist

# ver logs en vivo
sudo journalctl -u crystalheist -f

# abrir solo el puerto del juego (cambien 5555 por el puerto elegido)
sudo ufw allow 5555/tcp
sudo ufw status
```

### 4.4b Actualizar el servidor (cada despliegue)

```
scp server/target/server.jar USUARIO@HOST_DEL_VPS:/tmp/server.jar
ssh USUARIO@HOST_DEL_VPS "sudo mv /tmp/server.jar /opt/crystalheist/server.jar && sudo chown crystal:crystal /opt/crystalheist/server.jar && sudo systemctl restart crystalheist"
```

Guárdenlo como `deploy.sh` en el repo (**sin** credenciales ni la IP escrita; que lo lea de una variable de entorno `VPS_HOST`).

## 5. Ajustes de código por jugar por internet (rol de red)

| Tema | Qué hacer | Por qué |
|---|---|---|
| **`TCP_NODELAY`** | `socket.setTcpNoDelay(true)` en cliente y servidor | Evita que el algoritmo de Nagle agrupe y retrase paquetes pequeños; mejora mucho la sensación de juego |
| **Keep-alive y timeouts** | `setKeepAlive(true)` y `setSoTimeout(...)` con mensajes `Ping` cada 2 s; si pasan 10 s sin recibir nada, se cierra | Detecta conexiones muertas |
| **Handshake con versión** | `Hello` lleva `protocolVersion`; el servidor rechaza si no coincide | Evita que un cliente viejo cause errores raros |
| **Clave del servidor** | `--password` en el servidor; el cliente la pide en la pantalla de conexión (el código de 4 letras de cada sala es otra cosa: ver `15`) | Evita que desconocidos usen el VPS |
| **Límites** | Máximo 3 jugadores + 0 espectadores, máximo de conexiones simultáneas por IP, tamaño máximo de mensaje, límite de mensajes por segundo | Protege el VPS |
| **Predicción del jugador local** | Pasa de "plus" a **recomendada** (ver `04`, sección 5) | Con latencia real, esperar al servidor para ver tu propio movimiento se siente pesado |
| **Buffer de interpolación ajustable** | 100 ms por defecto, configurable hasta 200 ms | Se adapta a la latencia |
| **Indicador de ping** | Visible en el HUD | Para diagnosticar en vivo |
| **Reconexión** | Si se cae el cliente, volver al menú con mensaje claro | Mejor impresión en la demo |

### Medir la latencia real (hagan esto pronto)

```
ping -c 20 HOST_DEL_VPS
```

| Ping medio | Qué esperar |
|---|---|
| Menor a 80 ms | Se juega cómodo con interpolación |
| 80 a 150 ms | Jugable con predicción y buffer de 150 ms |
| Mayor a 150 ms | Incómodo; usar hotspot, otra red o modo local |

Midan **desde el salón** y también desde casa. Lo que se mida en casa no vale para el salón.

## 6. Plan de contingencia: la demo no debe depender de una sola cosa

Como el proyecto **se entrega y se prueba en clase**, quien lo pruebe puede estar en una PC sin acceso a su VPS. Hay que garantizar que corra **sin** el VPS.

| Nivel | Modo | Cuándo | Cómo |
|---|---|---|---|
| 1 | **VPS público** | Demo principal | Cliente con servidor por defecto (nombre de host + puerto) |
| 2 | **Modo local en una PC** | La profesora o ustedes sin internet | `run-demo.sh` / `run-demo.bat` levanta servidor + 3 clientes (ver `08`) |
| 3 | **Servidor embebido ("Alojar partida")** | LAN o hotspot sin VPS | Botón en el menú que arranca el servidor en un hilo dentro del cliente; los otros 2 se conectan a la IP local |
| 4 | **Video de respaldo** | Todo falla | Grabado en F4 |

Ajustes necesarios:

- El **servidor ya es headless**, así que el nivel 3 cuesta poco: `GameServer.start(port)` se llama desde un hilo y el cliente se conecta a `localhost`.
- En el menú de conexión: lista desplegable **"Servidor público" / "Local" / "Otro (IP)"**, más el campo de puerto y el de clave del servidor (el código de sala se usa después, ver `15`).
- **El README debe explicar los 3 modos en menos de 10 líneas.**
- El diseño completo de los modos **Online y LAN** (menús, descubrimiento UDP, firewall y pruebas) está en `13-modo-lan-y-online.md`.
- Dejar por defecto algo que **funcione sin configuración** para quien clone el repo. Si el default es el VPS y este está caído, el jugador debe ver un mensaje claro y la opción de "Jugar en local".

## 7. Seguridad y buenas prácticas

- **Repo público = IP visible.** No escriban la IP ni claves en el código ni en commits. Usen un **nombre de host** (un dominio o un nombre DNS gratuito) en el archivo de configuración del cliente.
- Exponer **solo** el puerto del juego; todo lo demás cerrado en `ufw`.
- El juego corre con un **usuario sin privilegios** (`crystal`) y sin shell, como en la unidad de systemd.
- Mantengan el acceso por SSH con claves y las protecciones que ya tengan en el VPS; no mezclen las claves del VPS con el repo.
- Registren (log) conexiones rechazadas por clave o por versión.
- **Después de la evaluación:** cierren el puerto o detengan el servicio (`sudo systemctl disable --now crystalheist`).
- Si el VPS aloja otras cosas, el servidor del juego con `-Xmx256m` no debería molestarlas; vigilen con `systemctl status` y `htop` durante las pruebas.

## 8. Cronograma de lo relacionado con el VPS

| Fecha | Hito | Dueño |
|---|---|---|
| Sáb 28 a lun 30/11 | **Prueba de puertos desde el salón** (sección 2) y medir ping; decidir puerto | Quien tenga el VPS + alguien en el salón |
| Mar 1/12 | Unificar JDK en `pom.xml`; spike de red local | Red |
| Mié 9/12 (fin de F2) | **Primer despliegue** en el VPS; 3 clientes por internet | Red |
| Sáb 12/12 (fin de F3) | Partida completa de Extracción en el VPS; medir lag real | Todos |
| Lun 14/12 | Playtest con latencia real; ajustar buffer y predicción | Red + Cliente |
| Mié 16/12 | Ensayo desde la **red del salón** si hay acceso (o con hotspot) | Todos |
| Jue 17/12 | Prueba final de los 3 modos (VPS, local, embebido); verificar README | Todos |
| Vie 18/12 | Entrega; servidor encendido y vigilado | Red |
| Después | Cerrar puerto y servicio | Red |

## 9. Checklist de despliegue

- [ ] El puerto elegido pasa desde la red del salón (o hay plan con hotspot)
- [ ] `ping` medido desde el salón y anotado
- [ ] Java del VPS compatible con el `release` del proyecto
- [ ] Servicio `crystalheist` activo y con reinicio automático
- [ ] `ufw` abre solo el puerto del juego
- [ ] Clave del servidor configurada y no commiteada
- [ ] `TCP_NODELAY`, timeouts y versión de protocolo implementados
- [ ] Menú con opciones Público / Local / Otro y campos de puerto y sala
- [ ] `run-demo.sh` y `run-demo.bat` probados en una PC limpia
- [ ] Botón "Alojar partida" funcionando (o descartado a conciencia)
- [ ] Video de respaldo grabado
- [ ] Plan para apagar el servicio después de la entrega
