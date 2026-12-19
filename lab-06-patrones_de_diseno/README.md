# lab 06 - patrones de diseno: safehome

sistema de control para casas inteligentes con los patrones singleton, command y observer. no usa colecciones ni arreglos.

## patrones

| patron | clases | que cubre |
|---|---|---|
| singleton | CerebroHogar, conectarConNodoMaestro() | una sola instancia central |
| command | Orden, ordenes concretas, CerebroHogar | cada accion es un objeto y solo se recuerda ultimaOperacionEfectuada |
| observer | ObservadorTerminal, TerminalUsuario, CerebroHogar | terminalPrincipal y terminalSecundaria reciben recibirAlertaBinaria() |

la justificacion esta en [docs/justificacion.md](docs/justificacion.md) y el diagrama en [docs/diagrama_clases.puml](docs/diagrama_clases.puml).

## ejecutar con ant

requiere jdk 27 y ant 1.10+.

```bash
ant compile
ant run
```

tambien se puede probar con maven:

```bash
mvn verify
```

## estructura

```text
lab-06-patrones_de_diseno/
├── 04_LabPatronesDiseño.pdf
├── README.md
├── build.xml
├── pom.xml
├── docs/
│   ├── justificacion.md
│   └── diagrama_clases.puml
└── src/
    ├── main/java/safehome/
    └── test/java/safehome/
```

## integrantes

- alessandro perez - 31.831.783
- jade salazar - 31.781.793
