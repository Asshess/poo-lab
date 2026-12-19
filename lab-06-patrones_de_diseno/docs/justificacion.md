# safehome - patrones usados

## que se pide

safehome necesita controlar luces, termostatos y cerraduras desde una app movil.
el procesador es de 8 bits, asi que no se pueden usar colecciones, arreglos ni listas de historial.
tambien pide un solo cerebrohogar, una orden por accion y avisar a dos terminales.

## patrones elegidos

- singleton: se usa en cerebrohogar para que exista una sola instancia y se obtenga con conectarConNodoMaestro(). el constructor es privado y la instancia se crea una sola vez.
- command: cada accion se guarda en un objeto que implementa orden. asi cerebrohogar solo llama ejecutar() y guarda la ultima orden en ultimaOperacionEfectuada. cada orden guarda su estado anterior para poder deshacer solo una vez.
- observer: las terminales implementan observadorTerminal y reciben recibirAlertaBinaria(). como no hay colecciones, cerebrohogar guarda las dos terminales en los campos terminalPrincipal y terminalSecundaria.

## sin colecciones

- no se usa list, map, arraylist, set ni colas en el codigo principal.
- el unico historial es la variable ultimaOperacionEfectuada.
- los dispositivos y las terminales se guardan en variables sueltas.
- cada orden solo guarda el estado anterior del dispositivo que cambia.

## como funciona

1. se obtiene la unica instancia con cerebroHogar.conectarConNodoMaestro().
2. se conectan la terminal principal y la terminal secundaria.
3. se crean los dispositivos y las ordenes concretas.
4. cerebrohogar ejecuta la orden y la guarda como ultima operacion.
5. el dispositivo cambia de estado y avisa a cerebrohogar, que llama a recibirAlertaBinaria() en las dos terminales.
6. deshacerUltimaOperacion() revierte solo la ultima orden y vuelve a avisar a las terminales.
