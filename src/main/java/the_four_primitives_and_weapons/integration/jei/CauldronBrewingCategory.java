package the_four_primitives_and_weapons.integration.jei;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.registries.ForgeRegistries;
import the_four_primitives_and_weapons.brewing.CauldronBrewingScript.Recipe;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModItems;

public final class CauldronBrewingCategory implements IRecipeCategory<Recipe> {
    public static final RecipeType<Recipe> TYPE = RecipeType.create("the_four_primitives_and_weapons", "cauldron_brewing", Recipe.class);
    private final IDrawable background, icon;
    public CauldronBrewingCategory(IGuiHelper gui) {
        background = gui.createBlankDrawable(170, 102);
        icon = gui.createDrawableIngredient(VanillaTypes.ITEM_STACK, new ItemStack(Items.CAULDRON));
    }
    @Override public RecipeType<Recipe> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("jei.maw.cauldron.title"); }
    @Override public IDrawable getBackground() { return background; }
    @Override public IDrawable getIcon() { return icon; }
    private static ItemStack potion(String id) { return PotionUtils.setPotion(new ItemStack(Items.POTION), BuiltInRegistries.POTION.get(new ResourceLocation(id))); }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, Recipe recipe, IFocusGroup focus) {
        builder.addSlot(RecipeIngredientRole.INPUT, 10, 12).addItemStack(potion(recipe.potion()));
        builder.addSlot(RecipeIngredientRole.INPUT, 50, 12).addItemStack(new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation(recipe.ingredient()))));
        builder.addSlot(RecipeIngredientRole.OUTPUT, 133, 12).addItemStack(potion(recipe.result()));
        builder.addSlot(RecipeIngredientRole.CATALYST, 10, 43).addItemStack(new ItemStack(recipe.heat() == 2
                ? TheFourPrimitivesAndWeaponsModItems.ALCHEMICAL_BURNER.get() : Items.CAMPFIRE));
    }
    @Override public void draw(Recipe recipe, IRecipeSlotsView slots, GuiGraphics g, double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        g.drawString(font, "+", 34, 17, 0xFF555555, false);
        g.drawString(font, "→", 91, 17, 0xFF555555, false);
        g.drawString(font, Component.translatable(recipe.heat() == 2 ? "jei.maw.cauldron.heat.high" : "jei.maw.cauldron.heat.normal"), 32, 47, 0xFF555555, false);
        g.drawWordWrap(font, Component.translatable("jei.maw.cauldron.batch"), 4, 70, 162, 0xFF555555);
    }
}
