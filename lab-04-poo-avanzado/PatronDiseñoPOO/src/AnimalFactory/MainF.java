/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package AnimalFactory;

/**
 *
 * @author Equipo
 */
public class MainF {

    /**
     * @param args the command line arguments
     */
    public static void main(String[] args) {
        // TODO code application logic here
       AnimalFactory factory = new DogFactory();
       Animal ani = factory.createAnimal();
       ani.sonido();
    }
    
}
