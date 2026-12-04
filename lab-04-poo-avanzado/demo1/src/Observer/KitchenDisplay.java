package Observer;

public class KitchenDisplay implements Observer {
    @Override
    public void update(String status) {
        System.out.println("Pantalla de cocina: " + status);
    }
}
