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
public interface ObservadorAlarma {
  void alarmaActivada(Alarma alarma);
  void alarmaDesactivada(Alarma alarma);
}
