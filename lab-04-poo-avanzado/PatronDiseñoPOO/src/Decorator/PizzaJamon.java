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
public class PizzaJamon extends QuesoDecorator {
   public PizzaJamon(Pizza pizza) {
        super(pizza);
  }
    
    @Override
  public String getNombre() {
      return super.getNombre() + ", Jamon";
   
  }

  @Override
  public double getPrecio() {
      return super.getPrecio() + 10.0;
   
  } 
}
