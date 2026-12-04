package TemplateMethod;

public class CoffeeRecipe extends BeverageRecipe {
    @Override
    protected void brew() {
        System.out.println("Colar el café");
    }

    @Override
    protected void addCondiments() {
        System.out.println("Añadir azúcar y leche");
    }
}
