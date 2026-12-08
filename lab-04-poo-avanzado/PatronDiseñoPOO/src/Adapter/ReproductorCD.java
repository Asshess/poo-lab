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
public class ReproductorCD implements DispositivoAudio {

    
    public void reproducirAudio() {
        System.out.println("Reproduce CD");// Reproducir audio en formato CD
    }
}
