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
public class PizzaHawaiana extends QuesoDecorator{
    public PizzaHawaiana(Pizza pizza) {
        super(pizza);
  }
    
    @Override
  public String getNombre() {
      return super.getNombre() + ", pina";
   
  }

  @Override
  public double getPrecio() {
      return super.getPrecio() + 5.0;
   
  } 
}
