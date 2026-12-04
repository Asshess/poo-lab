package TemplateMethod;

public class TeaRecipe extends BeverageRecipe {
    @Override
    protected void brew() {
        System.out.println("Infusionar el té");
    }

    @Override
    protected void addCondiments() {
        System.out.println("Añadir limón");
    }
}
