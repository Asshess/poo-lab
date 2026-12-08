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
public class MainObserver {

    /**
     * @param args the command line arguments
     */
    public static void main(String[] args) {
        // TODO code application logic here
        AlarmaBasicaNotificador alarma = new AlarmaBasicaNotificador(1);

        Usuario usuario1 = new Usuario("Carlos");
        Usuario usuario2 = new Usuario("Jannelly");
        Usuario usuario3 = new Usuario("Maria");  
        alarma.registrarObservador(usuario1);
        alarma.registrarObservador(usuario2);
        alarma.registrarObservador(usuario3);
      
        alarma.activar();
        alarma.desactivar();
        
        alarma.eliminarObservador(usuario1);
        alarma.eliminarObservador(usuario2);
        alarma.eliminarObservador(usuario3);
        
    }
    
}
