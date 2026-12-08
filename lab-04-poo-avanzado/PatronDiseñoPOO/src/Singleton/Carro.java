/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package Singleton;

/**
 *
 * @author Equipo
 */
public class Carro {

    private static Carro instance;
   

    private Carro() {
       
    }

    public static Carro getInstance() {
        if (instance == null) {
            instance = new Carro();
            System.out.println("Instancia de carro creada");
        }
        else
            System.out.println("Instancia de carro YA Existe");
        
        return instance;
    }
    
    
}
