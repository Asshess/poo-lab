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
public class InvocadorCalculadora {
    private Command currentCommand;
    
       
     public void setCommand(Command command) {
        this.currentCommand = command;
    }
     
    public void ejecutar (){
        if (currentCommand != null)
            currentCommand.execute();
             
        }
    
    
    
  }

    
    

