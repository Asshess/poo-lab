/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package Adapter;

/**
 *
 * @author Equipo
 */
public class MainAdapter {

    /**
     * @param args the command line arguments
     */
    public static void main(String[] args) {
        // TODO code application logic here
        ReproductorCD reproductorCD = new ReproductorCD();
        // Reproducir audio en CD
        reproductorCD.reproducirAudio();
        
        ReproductorMP3 reproductorMP3 = new ReproductorMP3();
        // Reproducir audio en formato MP3
        reproductorMP3.reproducirMP3();
        
        AdaptadorReproductorCD adaptadorReproductorCD = new AdaptadorReproductorCD(reproductorMP3);
 

        // Reproducir CD de mp3
        adaptadorReproductorCD.reproducirAudio();
    }
    
}
