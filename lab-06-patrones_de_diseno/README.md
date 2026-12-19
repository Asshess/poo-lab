# Lab 06 — Patrones de Diseño: SafeHome

Sistema de control para casas inteligentes que aplica los patrones **Singleton**, **Command** y **Observer** sin usar colecciones ni arreglos, respetando la restricción de memoria de 8 bits.

## Patrones

| Patrón | Participantes | Requerimiento cubierto |
|---|---|---|
| Singleton | `CerebroHogar.conectarConNodoMaestro()` | Un único nodo maestro, sin duplicados. |
| Command | `Orden`, órdenes concretas, `CerebroHogar` como invocador | Cada acción es un objeto independiente y solo se recuerda `ultimaOperacionEfectuada`, con deshacer de un nivel. |
| Observer | `ObservadorTerminal`, `TerminalUsuario`, `CerebroHogar` como sujeto | `terminalPrincipal` y `terminalSecundaria` reciben automáticamente `recibirAlertaBinaria()` al cambiar un dispositivo. |

La justificación completa está en [`docs/justificacion.md`](docs/justificacion.md) y el diagrama de clases en [`docs/diagrama_clases.puml`](docs/diagrama_clases.puml).

## Cómo ejecutar

Requiere JDK 27 y Maven 3.10+.

```bash
mvn verify
mvn -q compile exec:java -Dexec.mainClass="safehome.Main"
```

## Estructura

```text
lab-06-patrones_de_diseno/
├── 04_LabPatronesDiseño.pdf
├── README.md
├── pom.xml
├── docs/
│   ├── justificacion.md
│   └── diagrama_clases.puml
└── src/
    ├── main/java/safehome/
    └── test/java/safehome/
```

## Integrantes

- Alessandro Pérez — 31.831.783
- Jade Salazar — 31.781.793
