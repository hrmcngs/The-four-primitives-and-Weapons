package the_four_primitives_and_weapons.brewing;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import the_four_primitives_and_weapons.event.CauldronPotionHandler;
import the_four_primitives_and_weapons.world.*;

/** World adapter for the compiled Lisp rules. Only recognized reactions consume ingredients. */
@Mod.EventBusSubscriber(modid = "the_four_primitives_and_weapons")
public final class CauldronBrewing {
    private static CauldronBrewingScript warnedScript;
    public static boolean heated(ServerLevel level, BlockPos pos) {
        return heatLevel(level, pos) > 0;
    }
    public static int heatLevel(ServerLevel level, BlockPos pos) {
        return heatLevel(CauldronBrewingReload.current(), level, pos);
    }
    private static int heatLevel(CauldronBrewingScript script, ServerLevel level, BlockPos pos) {
        var below = level.getBlockState(pos.below());
        var facts = new CauldronBrewingScript.HeatContext(
                level.getBlockEntity(pos.below()) instanceof AlchemicalBurnerBlockEntity burner && burner.burning(),
                below.is(BlockTags.FIRE), below.is(Blocks.MAGMA_BLOCK), below.getFluidState().is(FluidTags.LAVA),
                below.is(BlockTags.CAMPFIRES) && below.hasProperty(CampfireBlock.LIT) && below.getValue(CampfireBlock.LIT));
        try { return script.heatLevel(facts); }
        catch (IllegalArgumentException error) { warn(script,error); return 0; }
    }
    private static void warn(CauldronBrewingScript script, IllegalArgumentException error) {
        if (warnedScript != script) {
            warnedScript = script;
            com.mojang.logging.LogUtils.getLogger().warn("Brewing Lisp failed; batch left untouched", error);
        }
    }
    private static CauldronBrewingScript.Recipe result(ServerLevel level, BlockPos pos, ItemStack ingredient) {
        return result(CauldronBrewingReload.current(), level, pos, ingredient);
    }
    private static CauldronBrewingScript.Recipe result(CauldronBrewingScript script, ServerLevel level, BlockPos pos, ItemStack ingredient) {
        if (ingredient.isEmpty() || !level.getBlockState(pos).is(Blocks.WATER_CAULDRON)
                || CauldronBloodData.get(level).has(pos)) return null;
        var potion = CauldronPotionData.get(level).getPotion(pos);
        if (potion.isEmpty()) potion = PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.WATER);
        return script.recipe(BuiltInRegistries.POTION.getKey(PotionUtils.getPotion(potion)).toString(),
                ForgeRegistries.ITEMS.getKey(ingredient.getItem()).toString());
    }
    public static boolean recognizes(ServerLevel level, BlockPos pos, ItemStack ingredient) { return result(level, pos, ingredient) != null; }
    public static boolean brew(ServerLevel level, BlockPos pos, ItemStack ingredient, boolean consume) {
        var script = CauldronBrewingReload.current();
        var recipe = result(script, level, pos, ingredient);
        if (recipe == null) return false;
        int heat = heatLevel(script, level, pos);
        if (heat < recipe.heat()) return false;
        var burner = level.getBlockEntity(pos.below()) instanceof AlchemicalBurnerBlockEntity b ? b : null;
        CauldronBrewingScript.Decision decision;
        try {
            decision = script.decide(new CauldronBrewingScript.Context(heat,
                    level.getBlockState(pos).getValue(LayeredCauldronBlock.LEVEL), burner == null ? 0 : burner.charges(), recipe.heat()));
        } catch (IllegalArgumentException error) {
            warn(script,error);
            return false;
        }
        if (!decision.allowed()) return false;
        if (burner != null) { if (!burner.spend(decision.fuelCost())) return false; }
        else if (decision.fuelCost() != 0) return false;
        var data = CauldronPotionData.get(level);
        var potion = data.getPotion(pos);
        if (potion.isEmpty()) potion = PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.WATER);
        PotionUtils.setPotion(potion, BuiltInRegistries.POTION.get(new ResourceLocation(recipe.result())));
        data.setPotion(pos, potion);
        data.setIngredient(pos, ingredient);
        int color = PotionUtils.getColor(potion);
        CauldronColorData.get(level).setColor(pos, color);
        CauldronPotionHandler.syncColor(level, pos, color);
        if (consume) {
            var remainder = ingredient.getCraftingRemainingItem();
            ingredient.shrink(1);
            if (!remainder.isEmpty()) Containers.dropItemStack(level, pos.getX() + .5, pos.getY() + 1.1, pos.getZ() + .5, remainder);
        }
        level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, .8f, 1);
        level.sendParticles(ParticleTypes.BUBBLE_POP, pos.getX() + .5, pos.getY() + .8, pos.getZ() + .5, 8, .2, .08, .2, 0);
        return true;
    }
    public static void tryDroppedIngredients(ServerLevel level, BlockPos pos) {
        if (!heated(level, pos)) return;
        var inside = new AABB(pos.getX() + .15, pos.getY() + .1, pos.getZ() + .15,
                pos.getX() + .85, pos.getY() + 1.05, pos.getZ() + .85);
        for (var item : level.getEntitiesOfClass(ItemEntity.class, inside, entity -> entity.isAlive() && !entity.getItem().isEmpty())) {
            var remaining = item.getItem().copy();
            if (brew(level, pos, remaining, true)) {
                if (remaining.isEmpty()) item.discard();
                else item.setItem(remaining);
                break; // At most one reaction per cauldron per existing six-tick update.
            }
        }
    }
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getLevel() instanceof ServerLevel level)) return;
        var pos = event.getPos();
        if (!level.getBlockState(pos).is(Blocks.WATER_CAULDRON)) return;
        var player = event.getEntity();
        var held = event.getItemStack();
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, event.getFace(), held)) return;
        // Vanilla buckets and water bottles must not replace an active brew with ordinary water.
        if (CauldronPotionData.get(level).has(pos) && (held.is(Items.BUCKET) || (held.is(Items.POTION) && PotionUtils.getPotion(held) == Potions.WATER
                && PotionUtils.getMobEffects(held).isEmpty()))) {
            event.setCanceled(true); event.setCancellationResult(InteractionResult.SUCCESS);
            player.displayClientMessage(Component.translatable("brewing.maw.use_bottle"), true);
            return;
        }
        var recipe = result(level, pos, held);
        if (recipe == null) return;
        event.setCanceled(true); event.setCancellationResult(InteractionResult.SUCCESS);
        if (heatLevel(level, pos) < recipe.heat()) {
            player.displayClientMessage(Component.translatable(recipe.heat() == 2 ? "brewing.maw.needs_high_heat" : "brewing.maw.needs_heat"), true);
            return;
        }
        if (brew(level, pos, held, !player.getAbilities().instabuild))
            player.displayClientMessage(Component.translatable("brewing.maw.finished", CauldronPotionData.get(level).getPotion(pos).getHoverName()), true);
        else player.displayClientMessage(Component.translatable("brewing.maw.conditions"), true);
    }
    @SubscribeEvent(priority = EventPriority.LOWEST) public static void broken(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level) clear(level, event.getPos());
    }
    @SubscribeEvent public static void exploded(ExplosionEvent.Detonate event) {
        if (event.getLevel() instanceof ServerLevel level)
            for (var pos : event.getAffectedBlocks()) clear(level, pos);
    }
    private static void clear(ServerLevel level, BlockPos pos) {
        if (!CauldronPotionData.get(level).has(pos)) return;
        CauldronPotionData.get(level).remove(pos);
        CauldronColorData.get(level).removeColor(pos);
        CauldronPotionHandler.syncRemove(level, pos);
    }
}
