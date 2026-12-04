package Observer;

import java.util.ArrayList;
import java.util.List;

/** Sujeto observable: avisa a todos sus suscriptores cuando cambia de estado. */
public class Order {

    private final List<Observer> observers = new ArrayList<>();
    private String status = "Pendiente";

    public void addObserver(Observer observer) {
        observers.add(observer);
    }

    public void setStatus(String status) {
        this.status = status;
        for (Observer observer : observers) {
            observer.update(status);
        }
    }

    public String getStatus() {
        return status;
    }
}
