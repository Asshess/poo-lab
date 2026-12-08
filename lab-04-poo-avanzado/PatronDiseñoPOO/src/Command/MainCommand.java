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
public class MainCommand {

    /**
     * @param args the command line arguments
     */
    public static void main(String[] args) {
        // TODO code application logic here
        // Crear el receptor (Calculadora)
        ReceiverCalc calculator = new ReceiverCalc();

        // Crear los comandos
        Command sumCommand = new SumarCommand(calculator, 5);
        Command resCommand = new RestarCommand(calculator, 3);
        Command mulCommand = new MultiplicarCommand(calculator, 3);
        Command divCommand = new DividirCommand(calculator, 3);
        
        // Crear el invocador
        InvocadorCalculadora invoker = new InvocadorCalculadora();

        // Configurar los comandos en el invocador
        invoker.setCommand(sumCommand);
        invoker.ejecutar(); // Suma 5
         System.out.println("Valor actual: " + calculator.getValor()); 

        invoker.setCommand(resCommand);
        invoker.ejecutar(); // Resta 3
        System.out.println("Valor actual: " + calculator.getValor()); 
        
        invoker.setCommand(mulCommand);
        invoker.ejecutar(); // multiplica 3
        System.out.println("Valor actual: " + calculator.getValor()); 
        
        invoker.setCommand(divCommand);
        invoker.ejecutar(); // divide 3
        System.out.println("Valor actual: " + calculator.getValor()); 
        // Obtener el valor actual de la calculadora
       
    }
}
        
       
        
        
        
        
        
        
        
        
        
        
        
        
        
        
     
    

