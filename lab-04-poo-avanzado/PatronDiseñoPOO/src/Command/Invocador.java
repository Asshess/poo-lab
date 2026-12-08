/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package Command;

/**
 *
 * @author Equipo
 */
public class Invocador {
    Command objeto;
    
    public void ejecutar (Command e){
        e.execute();
    
    }
}
