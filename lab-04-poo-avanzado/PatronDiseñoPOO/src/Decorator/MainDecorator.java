/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package Decorator;

/**
 *
 * @author Equipo
 */
public class MainDecorator {

    /**
     * @param args the command line arguments
     */
    public static void main(String[] args) {
        // TODO code application logic here
        //PizzaBasica pizzaBasica = new PizzaBasica();
        PizzaBasica pizzaBasica = new PizzaBasica();
        System.out.println(pizzaBasica.getNombre()); // "Pizza básica"
        System.out.println(pizzaBasica.getPrecio()); // 10.0
        
        QuesoDecorator PizzaQueso  = new PizzaHawaiana(new PizzaJamon(new PizzaBasica()));
                                        
        System.out.println(PizzaQueso.getNombre()); // "Pizza básica con pina"
        System.out.println(PizzaQueso.getPrecio()); // 15.0
        
        PizzaQueso  = new PizzaJamon(new PizzaBasica());
        System.out.println(PizzaQueso.getNombre()); // "Pizza básica con Jamon"
        System.out.println(PizzaQueso.getPrecio()); // 20.0
    }
    
}
