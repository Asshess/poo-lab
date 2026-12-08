package demo1;

import demo1.Cafes.CafeSimple;
import demo1.Cafes.ConLeche;

public class Main {
    public static void main(String[] args) {
        Bebida pedido = new CafeSimple();
        pedido = new ConLeche(pedido);

        // TODO: envuelve también con chocolate y crema batida
        // TODO: imprime la descripción y el costo total del pedido

        System.out.println(pedido.getDescripcion());
    }
}
