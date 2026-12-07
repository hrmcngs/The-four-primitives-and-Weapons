package the_four_primitives_and_weapons.brewing;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;

/** Atomic Minecraft queries. Lisp owns iteration, filtering and recipe construction. */
public final class CauldronBrewingRecipes implements CauldronBrewingScript.RecipeAccess {
    @Override public List<String> registryPage(String name, int offset) {
        return switch (name) {
            case "item" -> page(BuiltInRegistries.ITEM, offset);
            case "potion" -> page(BuiltInRegistries.POTION, offset);
            default -> throw new IllegalArgumentException("Unknown registry: " + name);
        };
    }
    private static <T> List<String> page(net.minecraft.core.Registry<T> registry, int offset) {
        var page = new ArrayList<String>();
        for (int i = offset; i < Math.min(registry.size(), offset + 512); i++) {
            page.add(registry.getKey(registry.byId(i)).toString());
        }
        return List.copyOf(page);
    }
    @Override public boolean isIngredient(String item) {
        return BrewingRecipeRegistry.isValidIngredient(new ItemStack(BuiltInRegistries.ITEM.get(new ResourceLocation(item))));
    }
    @Override public List<Object> output(String potion, String ingredient) {
        var input = PotionUtils.setPotion(new ItemStack(Items.POTION), BuiltInRegistries.POTION.get(new ResourceLocation(potion)));
        var output = BrewingRecipeRegistry.getOutput(input,
                new ItemStack(BuiltInRegistries.ITEM.get(new ResourceLocation(ingredient))));
        var result = PotionUtils.getPotion(output);
        var canonical = PotionUtils.setPotion(new ItemStack(Items.POTION), result);
        // Report facts, including empty/unchanged/non-potion results. Lisp decides which to keep.
        return List.of(BuiltInRegistries.ITEM.getKey(output.getItem()).toString(), output.getCount(),
                BuiltInRegistries.POTION.getKey(result).toString(), ItemStack.isSameItemSameTags(output, canonical));
    }
}
