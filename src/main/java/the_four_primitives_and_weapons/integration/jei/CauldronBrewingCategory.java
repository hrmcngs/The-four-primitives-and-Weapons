package the_four_primitives_and_weapons.integration.jei;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.registries.ForgeRegistries;
import the_four_primitives_and_weapons.brewing.CauldronBrewingScript.Recipe;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModItems;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModBlocks;
import the_four_primitives_and_weapons.brewing.AlchemicalBurnerBlock;

public final class CauldronBrewingCategory implements IRecipeCategory<Recipe> {
    public static final RecipeType<Recipe> TYPE = RecipeType.create("the_four_primitives_and_weapons", "cauldron_brewing", Recipe.class);
    private static final int WIDTH = 180, HEIGHT = 176;
    private static final int INPUT_X = 14, POTION_Y = 52, INGREDIENT_Y = 78;
    private static final int OUTPUT_X = 148, OUTPUT_Y = 66, HEATER_Y = 102;
    private static final ResourceLocation WATER = new ResourceLocation("minecraft", "block/water_still");
    private final IDrawable background, icon;
    public CauldronBrewingCategory(IGuiHelper gui) {
        background = gui.createBlankDrawable(WIDTH, HEIGHT);
        icon = gui.createDrawableIngredient(VanillaTypes.ITEM_STACK, new ItemStack(Items.CAULDRON));
    }
    @Override public RecipeType<Recipe> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("jei.maw.cauldron.title"); }
    @Override public IDrawable getBackground() { return background; }
    @Override public IDrawable getIcon() { return icon; }
    private static ItemStack potion(String id) { return PotionUtils.setPotion(new ItemStack(Items.POTION), BuiltInRegistries.POTION.get(new ResourceLocation(id))); }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, Recipe recipe, IFocusGroup focus) {
        builder.addSlot(RecipeIngredientRole.INPUT, INPUT_X, POTION_Y).addItemStack(potion(recipe.potion()));
        builder.addSlot(RecipeIngredientRole.INPUT, INPUT_X, INGREDIENT_Y).addItemStack(new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation(recipe.ingredient()))));
        builder.addSlot(RecipeIngredientRole.CATALYST, INPUT_X + 24, HEATER_Y).addItemStack(new ItemStack(TheFourPrimitivesAndWeaponsModItems.CAULDRON_STIRRER.get()));
        builder.addSlot(RecipeIngredientRole.OUTPUT, OUTPUT_X, OUTPUT_Y).addItemStack(potion(recipe.result()));
        builder.addSlot(RecipeIngredientRole.CATALYST, INPUT_X, HEATER_Y).addItemStack(new ItemStack(recipe.heat() == 2
                ? TheFourPrimitivesAndWeaponsModItems.ALCHEMICAL_BURNER.get() : Items.CAMPFIRE));
    }
    @Override public void draw(Recipe recipe, IRecipeSlotsView slots, GuiGraphics g, double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        g.drawCenteredString(font, Component.translatable(recipe.heat() == 2 ? "jei.maw.cauldron.heat.high" : "jei.maw.cauldron.heat.normal"), WIDTH / 2, 7, 0xFF555555);
        g.fill(4, 28, WIDTH - 4, 122, 0x0C000000);
        slotBackground(g, INPUT_X, POTION_Y);
        slotBackground(g, INPUT_X, INGREDIENT_Y);
        slotBackground(g, OUTPUT_X, OUTPUT_Y);
        slotBackground(g, INPUT_X, HEATER_Y);
        slotBackground(g, INPUT_X + 24, HEATER_Y);
        g.drawString(font, "+", INPUT_X + 5, POTION_Y + 17, 0xFF666666, false);
        g.drawString(font, "→", 42, 70, 0xFF555555, false);
        g.drawString(font, "→", 124, 70, 0xFF555555, false);
        renderApparatus(g, recipe);
        g.drawWordWrap(font, Component.translatable("jei.maw.cauldron.batch"), 6, 128, WIDTH - 12, 0xFF555555);
    }
    private static void slotBackground(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF8B8B8B);
        g.fill(x - 1, y - 1, x + 17, y, 0xFF555555);
        g.fill(x - 1, y - 1, x, y + 17, 0xFF555555);
        g.fill(x + 16, y, x + 17, y + 17, 0xFFE2E2E2);
        g.fill(x, y + 16, x + 17, y + 17, 0xFFE2E2E2);
    }
    private static void renderApparatus(GuiGraphics g, Recipe recipe) {
        var mc = Minecraft.getInstance();
        var pose = g.pose();
        g.flush();
        pose.pushPose();
        try {
            pose.translate(94, 104, 100);
            pose.scale(26, -26, 26);
            pose.mulPose(Axis.XP.rotationDegrees(25));
            pose.mulPose(Axis.YP.rotationDegrees(40));
            pose.translate(-.5, 0, -.5);
            Lighting.setupFor3DItems();
            var heater = TheFourPrimitivesAndWeaponsModBlocks.ALCHEMICAL_BURNER.get()
                    .defaultBlockState().setValue(AlchemicalBurnerBlock.LIT, true);
            mc.getBlockRenderer().renderSingleBlock(heater, pose, g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            pose.translate(0, 1, 0);
            mc.getBlockRenderer().renderSingleBlock(Blocks.CAULDRON.defaultBlockState(), pose, g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            // Explicit tint avoids sampling or changing the color cache of a real world's cauldron.
            float time = mc.level == null ? 0 : (mc.level.getGameTime() % 24000) + mc.getFrameTime();
            float cycle = time % 160;
            renderLiquid(g, PotionUtils.getColor(potion(cycle < 120 ? recipe.potion() : recipe.result())));
            g.flush();
            var ingredient = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation(recipe.ingredient())));
            the_four_primitives_and_weapons.client.CauldronIngredientRenderer.renderItem(pose, g.bufferSource(), ingredient,
                    mc.level, LightTexture.FULL_BRIGHT, .92, time);
            the_four_primitives_and_weapons.client.CauldronIngredientRenderer.renderStirrer(pose, g.bufferSource(), mc.level,
                    LightTexture.FULL_BRIGHT, .875, cycle < 75 ? cycle * 15 : 0);
            g.flush();
        } finally {
            pose.popPose();
            Lighting.setupFor3DItems();
        }
    }
    private static void renderLiquid(GuiGraphics g, int color) {
        var sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(WATER);
        var vertices = g.bufferSource().getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
        var pose = g.pose().last();
        liquidVertex(vertices, pose, .125f, .125f, sprite.getU0(), sprite.getV0(), color);
        liquidVertex(vertices, pose, .125f, .875f, sprite.getU0(), sprite.getV1(), color);
        liquidVertex(vertices, pose, .875f, .875f, sprite.getU1(), sprite.getV1(), color);
        liquidVertex(vertices, pose, .875f, .125f, sprite.getU1(), sprite.getV0(), color);
    }
    private static void liquidVertex(VertexConsumer vertices, PoseStack.Pose pose, float x, float z, float u, float v, int color) {
        vertices.vertex(pose.pose(), x, .875f, z).color((color >> 16) & 255, (color >> 8) & 255, color & 255, 230)
                .uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(pose.normal(), 0, 1, 0).endVertex();
    }
}
