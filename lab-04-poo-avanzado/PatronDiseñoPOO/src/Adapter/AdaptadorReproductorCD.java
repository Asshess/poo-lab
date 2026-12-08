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
public class AdaptadorReproductorCD implements DispositivoAudio {

    private ReproductorMP3 reproductorMP3;

    public AdaptadorReproductorCD(ReproductorMP3 reproductorMP3) {
        this.reproductorMP3 = reproductorMP3;
    }

    @Override
    public void reproducirAudio() {
        // Reproduce un CD de mp3
        System.out.print("Reproduce CD y ");
        reproductorMP3.reproducirMP3();
    }
}
