# SafeHome — Identificación y justificación de patrones

## Planteamiento

SafeHome necesita controlar luces, termostatos y cerraduras desde una aplicación móvil, con un procesador de 8 bits que **prohíbe colecciones** (`List`, `Map`, `ArrayList`, etc.), arreglos y listas de historial. Además, debe existir un único `CerebroHogar`, cada acción debe encapsularse como objeto y las dos terminales de usuario deben recibir alertas automáticas cuando un dispositivo cambia de estado.

## Patrones seleccionados

| Requerimiento | Patrón | Justificación |
|---|---|---|
| Un único `CerebroHogar`, obtenido con `conectarConNodoMaestro()` y sin duplicados | **Singleton** | Garantiza una sola instancia del nodo maestro y un punto de acceso global controlado. El constructor es privado y la instancia se crea de forma diferida y sincronizada. |
| Cada acción (encender luz, ajustar termostato, bloquear puerta) es un objeto independiente; el cerebro invoca la orden y recuerda solo la última en `ultimaOperacionEfectuada` | **Command** | Encapsula petición, receptor y estado necesario para deshacer en un objeto `Orden`. El `CerebroHogar` actúa como invocador y solo guarda una referencia a la última orden, sin historial ni colecciones. Cada orden concreta conserva su estado anterior para permitir un "deshacer" de un solo nivel. |
| Las dos terminales reciben automáticamente una alerta cuando cambia un dispositivo, con `recibirAlertaBinaria()` | **Observer** | Define el contrato `ObservadorTerminal` y notifica a los observadores registrados cuando cambia el estado de un dispositivo. Como no se permiten colecciones, el sujeto (`CerebroHogar`) mantiene exactamente dos campos manuales: `terminalPrincipal` y `terminalSecundaria`. |

## Cumplimiento de las restricciones de memoria

- No se usa ninguna colección de Java ni arreglos como estructura de datos en el código de producción (el único `String[] args` es la firma obligatoria de `main`).
- El único "historial" es el campo `ultimaOperacionEfectuada`, de tipo `Orden`.
- Los dispositivos y las terminales se referencian mediante campos individuales.
- Cada orden concreta guarda únicamente el estado anterior del dispositivo que modifica.

## Flujo principal

1. Un cliente obtiene la única instancia con `CerebroHogar.conectarConNodoMaestro()`.
2. Conecta `terminalPrincipal` y `terminalSecundaria` mediante los métodos de registro.
3. Crea los dispositivos (receptores) y las órdenes concretas (`EncenderLuzOrden`, `AjustarTermostatoOrden`, `BloquearPuertaOrden`, etc.).
4. `CerebroHogar.ejecutarOrden(orden)` ejecuta la orden y la guarda en `ultimaOperacionEfectuada`.
5. El dispositivo cambia su estado y notifica al `CerebroHogar`, que llama a `recibirAlertaBinaria()` en ambas terminales.
6. `CerebroHogar.deshacerUltimaOperacion()` deshace solo la última orden y notifica el nuevo cambio de estado.
