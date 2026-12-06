package the_four_primitives_and_weapons.integration.jei;

import java.util.*;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import the_four_primitives_and_weapons.brewing.CauldronBrewingScript.Recipe;
import the_four_primitives_and_weapons.client.CauldronBrewingClientRecipes;

/** JEI 15 supports hide/unhide and add, so reuse canonical objects when a recipe returns. */
public final class CauldronBrewingJeiSync {
    private static IJeiRuntime runtime;
    private static final JeiRecipeSnapshot<Recipe> index = new JeiRecipeSnapshot<>();
    public static void register(IRecipeRegistration registration) {
        runtime = null;
        index.reset(CauldronBrewingClientRecipes.current());
        registration.addRecipes(CauldronBrewingCategory.TYPE, index.shown());
    }
    public static void available(IJeiRuntime instance) { runtime = instance; refresh(CauldronBrewingClientRecipes.current()); }
    public static void unavailable() { runtime = null; index.reset(List.of()); }
    public static void refresh(List<Recipe> recipes) {
        if (runtime == null) return;
        var manager = runtime.getRecipeManager();
        var change = index.update(recipes);
        manager.hideRecipes(CauldronBrewingCategory.TYPE, change.hide());
        if (!change.add().isEmpty()) manager.addRecipes(CauldronBrewingCategory.TYPE, change.add());
        manager.unhideRecipes(CauldronBrewingCategory.TYPE, change.show());
        if (change.show().isEmpty()) manager.hideRecipeCategory(CauldronBrewingCategory.TYPE);
        else manager.unhideRecipeCategory(CauldronBrewingCategory.TYPE);
    }
}
