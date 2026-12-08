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
public class PizzaBasica implements Pizza {

  private String nombre = "Pizza básica con salsa";
  private double precio = 10.0;

  @Override
  public String getNombre() {
    return nombre;
  }

  @Override
  public double getPrecio() {
    return precio;
  }
}