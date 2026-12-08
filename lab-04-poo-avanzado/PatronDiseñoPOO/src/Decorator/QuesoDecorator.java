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
public  abstract class QuesoDecorator implements Pizza {

  private Pizza pizza;

  public QuesoDecorator(Pizza pizza) {
    this.pizza = pizza;
  }

  @Override
  public String getNombre() {
    return pizza.getNombre() + ", queso";
  }

  @Override
  public double getPrecio() {
    return pizza.getPrecio() + 2.0;
  }
}
