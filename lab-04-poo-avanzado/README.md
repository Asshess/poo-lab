# Patrones de diseno

Ejemplos de patrones de diseño en Java, ambientados en una cafetería. Cada patrón vive en su propio paquete dentro de `demo1/src/` y tiene un `Demo` ejecutable.

| Patrón | Paquete | Qué muestra |
|---|---|---|
| Singleton | `Singleton` | Una única instancia compartida y creada bajo demanda. |
| Factory Method | `FactoryMethod` | Cada fábrica concreta decide qué bebida instanciar. |
| Builder | `Builder` | Pedidos inmutables construidos paso a paso. |
| Adapter | `Adapter` | Una impresora antigua se usa con la interfaz nueva. |
| Decorator | `Decorator` | Extras (leche, azúcar) que envuelven un café y suman costo. |
| Facade | `Facade` | Una llamada coordina inventario, caja y barista. |
| Observer | `Observer` | Cliente y pantalla de cocina reaccionan a los cambios del pedido. |
| Strategy | `Strategy` | El pago cambia de tarjeta a efectivo o móvil en tiempo de ejecución. |
| Template Method | `TemplateMethod` | La receta fija los pasos y las subclases rellenan los variables. |

## Ejecutar

```bash
cd demo1
ant run
```

Todos los demos se ejecutan en orden desde `Main`. Para correr uno solo:

```bash
ant compile
java -cp build/classes FactoryMethod.Demo
```
