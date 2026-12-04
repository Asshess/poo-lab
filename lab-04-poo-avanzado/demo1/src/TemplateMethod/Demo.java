package TemplateMethod;

public class Demo {
    public static void run() {
        System.out.println("=== Template Method ===");

        BeverageRecipe coffee = new CoffeeRecipe();
        BeverageRecipe tea = new TeaRecipe();

        System.out.println("Preparando café:");
        coffee.prepare();

        System.out.println("Preparando té:");
        tea.prepare();
        System.out.println();
    }

    public static void main(String[] args) {
        run();
    }
}
