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
public class SumarCommand implements Command {

  private ReceiverCalc calculadora;
  private int valor;

  public SumarCommand(ReceiverCalc calc, int numero1)
  { this.calculadora=calc;
    this.valor = numero1;
    
  }

  @Override
  public boolean execute() {
    calculadora.sumar(valor);
    return true;
  }
}
