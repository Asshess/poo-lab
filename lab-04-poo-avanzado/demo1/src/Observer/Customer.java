package Observer;

public class Customer implements Observer {

    private final String name;

    public Customer(String name) {
        this.name = name;
    }

    @Override
    public void update(String status) {
        System.out.println("Cliente " + name + " recibe: " + status);
    }
}
