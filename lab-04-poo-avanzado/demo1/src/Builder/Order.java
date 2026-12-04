package Builder;

/**
 * Pedido inmutable: se construye paso a paso con el Builder interno.
 * Evita constructores con muchos parámetros y valores booleanos sueltos.
 */
public class Order {

    private final String customer;
    private final String beverage;
    private final String size;
    private final boolean extraShot;
    private final boolean takeaway;

    private Order(Builder builder) {
        this.customer = builder.customer;
        this.beverage = builder.beverage;
        this.size = builder.size;
        this.extraShot = builder.extraShot;
        this.takeaway = builder.takeaway;
    }

    @Override
    public String toString() {
        return "Pedido de " + customer + ": " + beverage
                + " (" + size + ")"
                + (extraShot ? " + shot extra" : "")
                + (takeaway ? " para llevar" : " para mesa");
    }

    public static class Builder {

        private final String customer;
        private final String beverage;
        private String size = "mediano";
        private boolean extraShot;
        private boolean takeaway;

        public Builder(String customer, String beverage) {
            this.customer = customer;
            this.beverage = beverage;
        }

        public Builder size(String size) {
            this.size = size;
            return this;
        }

        public Builder extraShot() {
            this.extraShot = true;
            return this;
        }

        public Builder takeaway() {
            this.takeaway = true;
            return this;
        }

        public Order build() {
            return new Order(this);
        }
    }
}
