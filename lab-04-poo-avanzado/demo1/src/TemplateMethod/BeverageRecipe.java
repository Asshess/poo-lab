package TemplateMethod;

/**
 * Plantilla: prepare() fija el orden de los pasos y no se puede sobrescribir.
 * Las subclases solo rellenan los pasos variables.
 */
public abstract class BeverageRecipe {

    public final void prepare() {
        boilWater();
        brew();
        pourInCup();
        addCondiments();
    }

    private void boilWater() {
        System.out.println("Hervir agua");
    }

    protected abstract void brew();

    private void pourInCup() {
        System.out.println("Servir en la taza");
    }

    protected abstract void addCondiments();
}
