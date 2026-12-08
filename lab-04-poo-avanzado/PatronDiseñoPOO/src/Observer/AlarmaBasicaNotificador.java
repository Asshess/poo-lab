/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package Observer;

import java.util.ArrayList;
import java.util.List;

/**
 *
 * @author Equipo
 */
public class AlarmaBasicaNotificador implements Alarma {

  private List<ObservadorAlarma> observadores;
  private  int id;
  private boolean activada;

  public AlarmaBasicaNotificador(int id) {
    this.id=id;
    this.observadores = new ArrayList<>();
    this.activada = false;
  }

  @Override
  public void activar() {
    this.activada = true;
    this.notificarObservadores();
  }

  @Override
  public void desactivar() {
    this.activada = false;
    this.notificarObservadores();
  }

  public int getId() {
        return id;
    }
  
  public void registrarObservador(ObservadorAlarma observador) {
    this.observadores.add(observador);
  }


  public void eliminarObservador(ObservadorAlarma observador) {
    this.observadores.remove(observador);
  }

  private void notificarObservadores() {
   
    for (ObservadorAlarma observador : this.observadores)
    { 
      if (activada == true)
            observador.alarmaActivada(this);
      else
       observador.alarmaDesactivada(this); 
     }
  }

   
}
