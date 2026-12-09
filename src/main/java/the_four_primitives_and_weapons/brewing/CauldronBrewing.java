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
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModItems;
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
    public static boolean recognizes(ServerLevel level, BlockPos pos, ItemStack ingredient) {
        if(ingredient.isEmpty()) return false;
        String id=ForgeRegistries.ITEMS.getKey(ingredient.getItem()).toString();
        return CauldronBrewingReload.current().recipes().stream().anyMatch(row -> row.ingredient().equals(id));
    }
    /** Stage one real ingredient. Neither the liquid identity nor its color changes here. */
    public static boolean stage(ServerLevel level, BlockPos pos, ItemStack ingredient, boolean consume) {
        return stageMany(level,pos,java.util.List.of(ingredient),consume);
    }
    public static boolean stageMany(ServerLevel level,BlockPos pos,java.util.List<ItemStack> ingredients,boolean consume) {
        if(ingredients.isEmpty() || ingredients.stream().anyMatch(stack -> stack.isEmpty() || !recognizes(level,pos,stack)) || !level.getBlockState(pos).is(Blocks.WATER_CAULDRON) || CauldronBloodData.get(level).has(pos)) return false;
        var mixing=CauldronMixingData.get(level);
        var potion=CauldronPotionData.get(level).getPotion(pos);
        String input=BuiltInRegistries.POTION.getKey(potion.isEmpty() ? Potions.WATER : PotionUtils.getPotion(potion)).toString();
        var proposed=new java.util.ArrayList<String>();
        for(var stack:mixing.ingredients(pos)) proposed.add(ForgeRegistries.ITEMS.getKey(stack.getItem()).toString());
        for(var ingredient:ingredients) proposed.add(ForgeRegistries.ITEMS.getKey(ingredient.getItem()).toString());
        java.util.List<Integer> order;
        try { order=CauldronBrewingReload.current().plan(input,proposed); }
        catch(IllegalArgumentException error) { warn(CauldronBrewingReload.current(),error); return false; }
        order=appendUnused(order,proposed.size());
        if(!mixing.stage(pos,ingredients,consume,order)) return false;
        var data=CauldronPotionData.get(level);
        if (!data.has(pos)) data.setPotion(pos, PotionUtils.setPotion(new ItemStack(Items.POTION),Potions.WATER));
        if(consume) for(var ingredient:ingredients) ingredient.shrink(1);
        CauldronIngredientSync.update(level,pos);
        level.playSound(null,pos,SoundEvents.BOTTLE_EMPTY,SoundSource.BLOCKS,.5f,1.2f);
        return true;
    }
    private static java.util.List<Integer> appendUnused(java.util.List<Integer> chosen,int size) {
        var order=new java.util.ArrayList<Integer>(); if(chosen!=null) order.addAll(chosen);
        for(int i=0;i<size;i++) if(!order.contains(i)) order.add(i); return order;
    }
    private static CauldronBrewingScript.Context context(ServerLevel level,BlockPos pos,int heat,int requiredHeat) {
        var mixing=CauldronMixingData.get(level);
        var burner=level.getBlockEntity(pos.below()) instanceof AlchemicalBurnerBlockEntity b ? b : null;
        return new CauldronBrewingScript.Context(heat,level.getBlockState(pos).getValue(LayeredCauldronBlock.LEVEL),
                burner==null ? 0 : burner.charges(),requiredHeat,mixing.reactionStirs(pos),mixing.heatTicks(pos));
    }
    private static void dissolve(ServerLevel level,BlockPos pos,CauldronBrewingScript script,int heat,int required) {
        var mixing=CauldronMixingData.get(level);
        var ctx=context(level,pos,heat,required);
        if(script.mixed(new CauldronBrewingScript.Context(ctx.heat(),ctx.volume(),ctx.fuel(),ctx.requiredHeat(),mixing.stirs(pos),ctx.heatTicks()))
                ) {
            var potion=CauldronPotionData.get(level).getPotion(pos);
            String input=BuiltInRegistries.POTION.getKey(potion.isEmpty() ? Potions.WATER : PotionUtils.getPotion(potion)).toString();
            var items=mixing.ingredients(pos).stream().map(stack -> ForgeRegistries.ITEMS.getKey(stack.getItem()).toString()).toList();
            var chosen=script.plan(input,items);
            if(chosen!=null) {
                var order=appendUnused(chosen,items.size()); mixing.reorder(pos,order);
                if(mixing.dissolve(pos,java.util.stream.IntStream.range(0,chosen.size()).boxed().toList())) CauldronIngredientSync.update(level,pos);
            } else if(mixing.dissolve(pos,java.util.List.of())) CauldronIngredientSync.update(level,pos);
        }
    }
    private static boolean complete(ServerLevel level,BlockPos pos) {
        var mixing=CauldronMixingData.get(level); var script=CauldronBrewingReload.current();
        var data=CauldronPotionData.get(level); var potion=data.getPotion(pos);
        if(potion.isEmpty()) potion=PotionUtils.setPotion(new ItemStack(Items.POTION),Potions.WATER);
        String result=BuiltInRegistries.POTION.getKey(PotionUtils.getPotion(potion)).toString();
        var all=mixing.ingredients(pos); var ready=new java.util.ArrayList<Integer>(); var ids=new java.util.ArrayList<String>();
        for(int i=0;i<all.size();i++) if(mixing.mixedStirs(pos,i)>0) {
            ready.add(i); ids.add(ForgeRegistries.ITEMS.getKey(all.get(i).getItem()).toString());
        }
        var burner=level.getBlockEntity(pos.below()) instanceof AlchemicalBurnerBlockEntity b ? b : null;
        int heat=heatLevel(script,level,pos), fuel=burner==null ? 0 : burner.charges(), cost=0;
        var used=new java.util.ArrayList<Integer>(); var remainders=new java.util.ArrayList<ItemStack>();
        try {
            var chosen=script.plan(result,ids); if(chosen==null) return false;
            for(int selected:chosen) {
                int index=ready.get(selected); var ingredient=all.get(index); var recipe=script.recipe(result,ids.get(selected));
                if(heat<recipe.heat()) return false;
                var decision=script.decide(new CauldronBrewingScript.Context(heat,
                        level.getBlockState(pos).getValue(LayeredCauldronBlock.LEVEL),fuel-cost,recipe.heat(),
                        mixing.mixedStirs(pos,index),mixing.heatTicks(pos)));
                if(!decision.allowed() || decision.fuelCost()>fuel-cost) return false;
                cost+=decision.fuelCost(); result=recipe.result(); used.add(index);
                if(mixing.refundable(pos,index)) {
                    var remainder=ingredient.getCraftingRemainingItem(); if(!remainder.isEmpty()) remainders.add(remainder);
                }
            }
        } catch(IllegalArgumentException error) { warn(script,error); return false; }
        // Commit once: no intermediate awkward potion, partial ingredient removal or partial fuel spend.
        if(burner!=null) { if(!burner.spend(cost)) return false; } else if(cost!=0) return false;
        PotionUtils.setPotion(potion,BuiltInRegistries.POTION.get(new ResourceLocation(result)));
        data.setPotion(pos,potion); mixing.finish(pos,used);
        for(var remainder:remainders) Containers.dropItemStack(level,pos.getX()+.5,pos.getY()+1.1,pos.getZ()+.5,remainder);
        int color=PotionUtils.getColor(potion); CauldronColorData.get(level).setColor(pos,color);
        CauldronPotionHandler.syncColor(level,pos,color);
        level.playSound(null,pos,SoundEvents.BREWING_STAND_BREW,SoundSource.BLOCKS,.8f,1);
        level.sendParticles(ParticleTypes.BUBBLE_POP,pos.getX()+.5,pos.getY()+.8,pos.getZ()+.5,8,.2,.08,.2,0);
        return true;
    }
    /** Called by the existing six-tick cauldron update; no block entity ticker is added. */
    public static void process(ServerLevel level,BlockPos pos) {
        var mixing=CauldronMixingData.get(level);
        if(!mixing.pending(pos) || !level.getBlockState(pos).is(Blocks.WATER_CAULDRON)
                || !mixing.beginProcess(pos,level.getGameTime())) return;
        var script=CauldronBrewingReload.current(); var recipe=result(script,level,pos,mixing.ingredient(pos));
        try { dissolve(level,pos,script,heatLevel(script,level,pos),recipe==null ? 1 : recipe.heat()); }
        catch(IllegalArgumentException error) { warn(script,error); return; }
        recipe=result(script,level,pos,mixing.ingredient(pos));
        if(recipe==null) return;
        int heat=heatLevel(script,level,pos);
        try { mixing.setHeatTicks(pos,script.process(context(level,pos,heat,recipe.heat()))); }
        catch(IllegalArgumentException error) { warn(script,error); return; }
        complete(level,pos);
    }
    private static boolean alreadyAdded(ItemEntity item,BlockPos pos) {
        return item.getPersistentData().contains("maw.cauldron_staged") && item.getPersistentData().getLong("maw.cauldron_staged")==pos.asLong();
    }
    private static void finishDrop(ItemEntity item,ItemStack remaining,BlockPos pos) {
        if(remaining.isEmpty()) { item.discard(); return; }
        item.setItem(remaining); item.getPersistentData().putLong("maw.cauldron_staged",pos.asLong());
        // Return surplus outside the bowl instead of re-inserting it on every cauldron update.
        item.setPos(pos.getX()+1.05,pos.getY()+1.1,pos.getZ()+.5); item.setDeltaMovement(.08,.05,0);
    }
    public static void tryDroppedIngredients(ServerLevel level, BlockPos pos) {
        process(level,pos);
        if (!level.getBlockState(pos).is(Blocks.WATER_CAULDRON)) return;
        var inside = new AABB(pos.getX() + .15, pos.getY() + .1, pos.getZ() + .15,
                pos.getX() + .85, pos.getY() + 1.05, pos.getZ() + .85);
        var dropped=level.getEntitiesOfClass(ItemEntity.class,inside,entity -> entity.isAlive() && !entity.getItem().isEmpty() && !alreadyAdded(entity,pos));
        var candidates=dropped.stream().filter(entity -> recognizes(level,pos,entity.getItem()))
                .limit(Math.max(0,8-CauldronMixingData.get(level).ingredients(pos).size())).toList();
        var stacks=candidates.stream().map(entity -> entity.getItem().copy()).toList();
        if(stageMany(level,pos,stacks,true)) {
            for(int i=0;i<candidates.size();i++) { finishDrop(candidates.get(i),stacks.get(i),pos); }
            return;
        }
        for(int pass=0;pass<8;pass++) {
            boolean added=false;
            for(var item:dropped) {
                if(!item.isAlive() || alreadyAdded(item,pos)) continue;
                var remaining=item.getItem().copy();
                if(stage(level,pos,remaining,true)) { added=true; finishDrop(item,remaining,pos); }
            }
            if(!added) break;
        }
    }
    private static void handled(PlayerInteractEvent.RightClickBlock event,String message,Object... args) {
        event.setCanceled(true); event.setCancellationResult(InteractionResult.SUCCESS);
        event.getEntity().displayClientMessage(Component.translatable(message,args),true);
    }
    private static void useInstalledRod(PlayerInteractEvent.RightClickBlock event,ServerLevel level,BlockPos pos) {
        var player=event.getEntity(); var mixing=CauldronMixingData.get(level);
        if(player.isShiftKeyDown()) {
            mixing.setRod(pos,false); player.getInventory().placeItemBackInInventory(new ItemStack(TheFourPrimitivesAndWeaponsModItems.CAULDRON_STIRRER.get()));
            CauldronIngredientSync.update(level,pos); handled(event,"brewing.maw.rod_removed"); return;
        }
        if(mixing.stir(pos,level.getGameTime())) {
            var script=CauldronBrewingReload.current();
            try { if(level.getBlockState(pos).is(Blocks.WATER_CAULDRON)) dissolve(level,pos,script,heatLevel(script,level,pos),1); }
            catch(IllegalArgumentException error) { warn(script,error); }
            CauldronIngredientSync.update(level,pos);
            level.playSound(null,pos,SoundEvents.BUCKET_FILL,SoundSource.BLOCKS,.35f,1.4f);
            level.sendParticles(ParticleTypes.SPLASH,pos.getX()+.5,pos.getY()+.8,pos.getZ()+.5,6,.15,.02,.15,0);
        }
        handled(event,mixing.pending(pos) ? "brewing.maw.stirred" : "brewing.maw.no_ingredient",mixing.stirs(pos));
    }
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        if(!(event.getLevel() instanceof ServerLevel level)) return;
        var pos=event.getPos(); var state=level.getBlockState(pos);
        if(!state.is(Blocks.CAULDRON) && !state.is(Blocks.WATER_CAULDRON)) return;
        var player=event.getEntity(); var held=event.getItemStack();
        if(!level.mayInteract(player,pos) || !player.mayUseItemAt(pos,event.getFace(),held)
                || CauldronBloodData.get(level).has(pos)) return;
        var mixing=CauldronMixingData.get(level);
        if(event.getHand()!=InteractionHand.MAIN_HAND) {
            if(mixing.pending(pos) || CauldronPotionData.get(level).has(pos)) handled(event,"brewing.maw.main_hand");
            return;
        }
        if(event.getHitVec().getLocation().y>pos.getY()+1 && !mixing.rod(pos)) {
            handled(event,"brewing.maw.rod_missing"); return;
        }
        if(held.is(TheFourPrimitivesAndWeaponsModItems.CAULDRON_STIRRER.get()) && !mixing.rod(pos)) {
            if(mixing.setRod(pos,true)) {
                if(!player.getAbilities().instabuild) held.shrink(1);
                CauldronIngredientSync.update(level,pos); handled(event,"brewing.maw.rod_installed");
            } else handled(event,"brewing.maw.rod_present");
            return;
        }
        // Visual-rod packets use an above-rim location, within vanilla's validated block-use bounds.
        // Treat this as mix/remove intent even if a newer look/motion update has already arrived.
        if(mixing.rod(pos) && (event.getHitVec().getLocation().y>pos.getY()+1 || held.is(TheFourPrimitivesAndWeaponsModItems.CAULDRON_STIRRER.get()))) {
            useInstalledRod(event,level,pos); return;
        }
        if(held.isEmpty() && !player.isShiftKeyDown() && state.is(Blocks.WATER_CAULDRON)) {
            double surface=(6+3*state.getValue(LayeredCauldronBlock.LEVEL))/16.0;
            var start=player.getEyePosition();
            var end=start.add(event.getHitVec().getLocation().subtract(start).normalize().scale(player.getAttributeValue(net.minecraftforge.common.ForgeMod.BLOCK_REACH.get())));
            int selected=CauldronIngredientLayout.pick(pos,mixing.displayIngredients(pos),surface,
                    mixing.motion(pos).angle(level.getGameTime(),0),start,end);
            boolean rodTarget=(mixing.rod(pos) && event.getHitVec().getLocation().y>pos.getY()+1) || CauldronIngredientLayout.targetsRod(pos,mixing.rod(pos),mixing.displayIngredients(pos),surface,mixing.motion(pos).angle(level.getGameTime(),0),start,end);
            if(!rodTarget && selected>=0 && mixing.canTake(pos,selected)) {
                var taken=mixing.take(pos,selected);
                if(!taken.isEmpty()) player.getInventory().placeItemBackInInventory(taken);
                CauldronIngredientSync.update(level,pos); handled(event,"brewing.maw.taken"); return;
            }
        }
        if(held.isEmpty() && mixing.rod(pos)) { useInstalledRod(event,level,pos); return; }
        if(state.is(Blocks.WATER_CAULDRON) && recognizes(level,pos,held)) {
            int added=0;
            int count=player.isShiftKeyDown() ? 8 : 1;
            for(int i=0;i<count && stage(level,pos,held,!player.getAbilities().instabuild);i++) added++;
            handled(event,added>0 ? (mixing.rod(pos) ? "brewing.maw.added" : "brewing.maw.needs_rod") : "brewing.maw.batch_full");
            return;
        }
        if(mixing.pending(pos)) {
            if(held.isEmpty() && player.isShiftKeyDown()) {
                var refunds=mixing.refunds(pos); mixing.cancel(pos);
                for(var refund:refunds) player.getInventory().placeItemBackInInventory(refund);
                CauldronIngredientSync.update(level,pos); handled(event,"brewing.maw.cancelled");
            } else handled(event,"brewing.maw.pending");
            return;
        }
        if(!state.is(Blocks.WATER_CAULDRON)) return;
        if(CauldronPotionData.get(level).has(pos) && (held.is(Items.BUCKET)
                || (held.is(Items.POTION) && PotionUtils.getPotion(held)==Potions.WATER && PotionUtils.getMobEffects(held).isEmpty()))) {
            handled(event,"brewing.maw.use_bottle"); return;
        }

    }
    @SubscribeEvent(priority = EventPriority.LOWEST) public static void broken(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level) clear(level, event.getPos(), !event.getPlayer().getAbilities().instabuild);
    }
    @SubscribeEvent public static void exploded(ExplosionEvent.Detonate event) {
        if (event.getLevel() instanceof ServerLevel level)
            for (var pos : event.getAffectedBlocks()) clear(level, pos, true);
    }
    private static void clear(ServerLevel level, BlockPos pos, boolean drops) {
        var mixing=CauldronMixingData.get(level);
        if(drops) {
            if(mixing.rod(pos)) Containers.dropItemStack(level,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,new ItemStack(TheFourPrimitivesAndWeaponsModItems.CAULDRON_STIRRER.get()));
            for(var refund:mixing.refunds(pos)) Containers.dropItemStack(level,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,refund);
        }
        mixing.remove(pos); CauldronPotionData.get(level).remove(pos);
        CauldronColorData.get(level).removeColor(pos); CauldronPotionHandler.syncRemove(level,pos);
    }
}
