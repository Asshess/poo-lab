/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package Observer;

/**
 *
 * @author Equipo
 */
public class Usuario implements ObservadorAlarma {
    String nombre;

    public String getNombre() {
        return nombre;
    }

    public Usuario(String nombre) {
        this.nombre = nombre;
    }

  @Override
  public void alarmaActivada(Alarma alarma) {
    System.out.println("Usuario: "+getNombre() + "-");
    System.out.println("La alarma " + alarma.getId() + " se ha activado");
  }

  @Override
  public void alarmaDesactivada(Alarma alarma) {
    System.out.print("Usuario: "+getNombre() + "-");
    System.out.println("La alarma " + alarma.getId() + " se ha desactivado");
  }
}
