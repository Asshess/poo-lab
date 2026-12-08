/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package Command;

public class ReceiverCalc  {
    private int valor;

    public ReceiverCalc() {
        this.valor = 0;
    }

    public int getValor() {
        return valor;
    }

    public void sumar(int valor) {
        this.valor += valor;
    }

    public void restar(int valor) {
        this.valor -= valor;
    }

    public void multiplicar(int valor) {
        this.valor *= valor;
    }

    public void dividir(int valor) {
        this.valor /= valor;
    }
   
   



}
