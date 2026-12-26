# Re-chequeo del VPS tras reinicio del servicio — 26/12/2026

Evidencia fresca de la re-ejecución de `run-vpscheck.sh` (F2 fase 6) después de
que el usuario reiniciara el servicio (`systemctl restart crystalheist`, nuevo
PID 34849, arranque 02:32:05 UTC) para limpiar la sala atascada por los
fantasmas de Tailscale (hallazgo conocido de fase 5; ver
`../../cierre-F2.md` §4.3).

## Veredicto: la sala atascada estaba causada por los fantasmas; el reinicio la limpió

- Sala **nueva ECTU** (antes la semilla del lobby era idéntica entre corridas:
  `7188486030596049235`, fijada en el `endMatch` de fase 5). Ahora:
  **semilla `1337667550616529213`**, estilo LABERINTO, `attempts=24`,
  `fallback=false`.
- **Partida empezó con 3 jugadores** (journal, `18-vps-partida.txt`).
- Mapa verificado por pixel scan: **932/934 = 99,79 %** (Ana 100 %, Luis 99,7 %,
  Sofi 99,7 %; `map-vps.txt` + `17*.png`).
- Movimiento: Luis **1058 px**, Sofi **1091 px** cambiados (mínimo 300).
- HUD del cliente: **PING 39 ms** (`16-vps-lobby-3.png` / OCR).
- Servicio: `active`, journal sin excepciones (`13`/`14`).

## Único «fallo» del chequeo: pérdida de ping (condición de red, no del servidor)

- Ping del chequeo: **19/20 (5 % pérdida)**, rtt 37,9/41,2/48,1 ms — el script
  exige 0 % y lo marcó FALLA (fase 5 fue 20/20).
- Ping diagnóstico posterior (50 paquetes): **49/50 (2 % pérdida)**, rtt
  37,9/38,7/48,4 ms. Pérdida **intermitente del enlace Tailscale**, no un bug
  del servidor: la partida completa funcionó por ese mismo enlace.

## Archivos

`13-vps-systemctl.txt`, `14-vps-journal.txt`, `15-vps-ping.txt`,
`16-vps-lobby-3.png`, `17-vps-match.png`, `17b-vps-match-before-move.png`,
`17c-vps-match-moved.png`, `18-vps-partida.txt`, `map-vps.txt`.

Datos sintéticos (nombres Ana/Luis/Sofi, semilla pública del log del servidor).
Las capturas de fase 5 (`../capturas/`) quedan intactas: son la evidencia que
referencia `../checkpoint-F2-fase-5.md`.