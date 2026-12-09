package the_four_primitives_and_weapons.client;

import java.util.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.level.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;
import the_four_primitives_and_weapons.brewing.CauldronIngredientSync;
import the_four_primitives_and_weapons.brewing.CauldronIngredientLayout;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;

/** Client-only visual items; no item entities or extra server tickers are created. */
public final class CauldronIngredientRenderer {
    private record Visual(List<ItemStack> items, boolean rod, boolean pending, the_four_primitives_and_weapons.brewing.CauldronStirMotion motion) {}
    private static final Map<BlockPos, Visual> ITEMS = new HashMap<>();
    public static void apply(CauldronIngredientSync.Snapshot message) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(message.dimension())) return;
        if (message.replace()) clearChunk(message.chunkX(), message.chunkZ());
        for (var entry : message.entries()) {
            var pos = BlockPos.of(entry.pos());
            var items=entry.pending() ? entry.ingredients().stream().map(ForgeRegistries.ITEMS::getValue)
                    .map(item -> item==null || item==Items.AIR ? ItemStack.EMPTY : new ItemStack(item)).toList() : List.<ItemStack>of();
            if(items.stream().allMatch(ItemStack::isEmpty) && !entry.rod()) ITEMS.remove(pos);
            else ITEMS.put(pos,new Visual(items,entry.rod(),entry.pending(),entry.motion()));
        }
    }
    private static void clearChunk(int x, int z) { ITEMS.keySet().removeIf(pos -> (pos.getX() >> 4) == x && (pos.getZ() >> 4) == z); }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { ITEMS.clear(); }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) { if (event.getLevel().isClientSide()) ITEMS.clear(); }
    @SubscribeEvent public static void chunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel().isClientSide()) clearChunk(event.getChunk().getPos().x, event.getChunk().getPos().z);
    }
    public static void renderItem(PoseStack pose, MultiBufferSource buffers, ItemStack stack, Level level, int light, double height, float time) {
        if (stack.isEmpty()) return;
        pose.pushPose();
        try {
            pose.translate(.5, height + .005 * Math.sin(time * .08), .5);
            pose.mulPose(Axis.YP.rotationDegrees(time * 1.5f));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.scale(.42f, .42f, .42f);
            Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, light,
                    OverlayTexture.NO_OVERLAY, pose, buffers, level, 0);
        } finally { pose.popPose(); }
    }
    public static void renderStirrer(PoseStack pose, MultiBufferSource buffers, Level level, int light, double height, float angle) {
        pose.pushPose();
        try {
            double radians=Math.toRadians(angle);
            pose.translate(.5+Math.sin(radians)*.27,.27,.5+Math.cos(radians)*.27);
            pose.mulPose(Axis.YP.rotationDegrees(angle)); pose.mulPose(Axis.XP.rotationDegrees(-12));
            pose.scale(.85f,.85f,.85f);
            pose.translate(0,.5,0);
            Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(
                    the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModItems.CAULDRON_STIRRER.get()),
                    ItemDisplayContext.FIXED,light,OverlayTexture.NO_OVERLAY,pose,buffers,level,0);
        } finally { pose.popPose(); }
    }
    /** Visual rods extend above the vanilla block; bridge those clicks into ordinary block-use packets. */
    public static BlockHitResult rodTarget() {
        var mc=Minecraft.getInstance(); if(mc.level==null || mc.player==null) return null;
        var start=mc.player.getEyePosition(1); double reach=mc.player.getAttributeValue(net.minecraftforge.common.ForgeMod.BLOCK_REACH.get());
        var end=start.add(mc.player.getViewVector(1).scale(reach));
        var obstruction=mc.level.clip(new net.minecraft.world.level.ClipContext(start,end,net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE,mc.player));
        BlockHitResult target=null; double nearest=Double.POSITIVE_INFINITY;
        for(var entry:ITEMS.entrySet()) {
            var pos=entry.getKey(); var visual=entry.getValue();
            if(!visual.rod() || !mc.level.hasChunkAt(pos) || pos.distToCenterSqr(start)>(reach+1)*(reach+1)) continue;
            var state=mc.level.getBlockState(pos); if(!state.is(Blocks.CAULDRON) && !state.is(Blocks.WATER_CAULDRON)) continue;
            double surface=state.is(Blocks.WATER_CAULDRON) ? (6+3*state.getValue(LayeredCauldronBlock.LEVEL))/16.0 : .4;
            float angle=visual.motion().angle(mc.level.getGameTime(),0);
            if(!CauldronIngredientLayout.targetsRod(pos,true,visual.items(),surface,angle,start,end)) continue;
            var hit=CauldronIngredientLayout.rodHit(pos,angle,start,end).orElseThrow(); double distance=start.distanceToSqr(hit);
            if(obstruction.getType()!=net.minecraft.world.phys.HitResult.Type.MISS && !obstruction.getBlockPos().equals(pos)
                    && start.distanceToSqr(obstruction.getLocation())<distance) continue;
            if(distance<nearest) { nearest=distance; target=new BlockHitResult(new Vec3(hit.x,Math.max(pos.getY()+1.01,Math.min(pos.getY()+1.45,hit.y)),hit.z),Direction.UP,pos,false); }
        }
        return target;
    }
    private static boolean transfers(ItemStack held) {
        var key=ForgeRegistries.ITEMS.getKey(held.getItem());
        return held.is(Items.POTION) || held.is(Items.GLASS_BOTTLE) || held.getItem() instanceof BucketItem
                || (key!=null && CauldronBrewingClientRecipes.current().stream().anyMatch(recipe -> recipe.ingredient().equals(key.toString())));
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void useRod(InputEvent.InteractionKeyMappingTriggered event) {
        if(!event.isUseItem() || event.getHand()!=InteractionHand.MAIN_HAND) return;
        var mc=Minecraft.getInstance();
        if(mc.screen!=null || mc.player==null || mc.gameMode==null) return;
        var hit=rodTarget(); if(hit==null) return;
        boolean transfer=transfers(mc.player.getMainHandItem());
        if(transfer) {
            var pos=hit.getBlockPos(); hit=new BlockHitResult(new Vec3(pos.getX()+.5,pos.getY()+.9,pos.getZ()+.5),Direction.UP,pos,false);
        }
        mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,hit);
        event.setSwingHand(true); event.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST,receiveCanceled=true)
    public static void predictRod(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        if(!event.getLevel().isClientSide() || event.getHand()!=InteractionHand.MAIN_HAND) return;
        var state=event.getLevel().getBlockState(event.getPos());
        if(!state.is(Blocks.CAULDRON) && !state.is(Blocks.WATER_CAULDRON)) return;
        var visual=ITEMS.get(event.getPos()); var held=event.getItemStack();
        var key=ForgeRegistries.ITEMS.getKey(held.getItem());
        boolean ingredient=key!=null && CauldronBrewingClientRecipes.current().stream().anyMatch(recipe -> recipe.ingredient().equals(key.toString()));
        boolean managed=visual!=null && (visual.rod() || visual.pending());
        if(!managed && !held.is(the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModItems.CAULDRON_STIRRER.get()) && !ingredient) return;
        // The server owns this interaction. Consume client prediction so the offhand cannot also fire.
        event.setCanceled(true); event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
    }
    private static int targeted(BlockPos pos,Visual visual,double surface,float partial) {
        var mc=Minecraft.getInstance();
        if(mc.player==null || mc.level==null || !(mc.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(pos)) return -1;
        var start=mc.player.getEyePosition(partial);
        var end=start.add(mc.player.getViewVector(partial).scale(mc.player.getAttributeValue(net.minecraftforge.common.ForgeMod.BLOCK_REACH.get())));
        if(CauldronIngredientLayout.targetsRod(pos,visual.rod(),visual.items(),surface,visual.motion().angle(mc.level.getGameTime(),partial),start,end)) return -1;
        return CauldronIngredientLayout.pick(pos,visual.items(),surface,visual.motion().angle(mc.level.getGameTime(),partial),start,end);
    }
    @SubscribeEvent public static void hover(RenderGuiOverlayEvent.Post event) {
        if(!event.getOverlay().id().getPath().equals("crosshair")) return;
        var mc=Minecraft.getInstance();
        if(mc.level==null || mc.player==null || mc.screen!=null) return;
        if(rodTarget()!=null) {
            event.getGuiGraphics().drawCenteredString(mc.font,Component.translatable(transfers(mc.player.getMainHandItem()) ? "brewing.maw.hover_transfer" : "brewing.maw.hover_stir"),
                    mc.getWindow().getGuiScaledWidth()/2,mc.getWindow().getGuiScaledHeight()/2+15,0xFFFFAA); return;
        }
        if(!(mc.hitResult instanceof BlockHitResult hit)) return;
        var pos=hit.getBlockPos(); var visual=ITEMS.get(pos); if(visual==null) return;
        var state=mc.level.getBlockState(pos); if(!state.is(Blocks.WATER_CAULDRON)) return;
        double surface=(6+3*state.getValue(LayeredCauldronBlock.LEVEL))/16.0;
        int selected=targeted(pos,visual,surface,mc.getFrameTime()); if(selected<0) return;
        var g=event.getGuiGraphics(); int x=mc.getWindow().getGuiScaledWidth()/2,y=mc.getWindow().getGuiScaledHeight()/2+15;
        g.drawCenteredString(mc.font,visual.items().get(selected).getHoverName(),x,y,0xFFFFFF);
        g.drawCenteredString(mc.font,Component.translatable("brewing.maw.hover_take"),x,y+11,0xFFFFAA);
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || ITEMS.isEmpty()) return;
        var mc=Minecraft.getInstance(); var level=mc.level; if(level==null) return;
        var camera=event.getCamera().getPosition(); var pose=event.getPoseStack(); var buffers=mc.renderBuffers().bufferSource();
        boolean rendered=false;
        for(var iterator=ITEMS.entrySet().iterator();iterator.hasNext();) {
            var entry=iterator.next(); var pos=entry.getKey(); if(!level.hasChunkAt(pos)) continue;
            var state=level.getBlockState(pos);
            if(!state.is(Blocks.WATER_CAULDRON) && !state.is(Blocks.CAULDRON)) { iterator.remove(); continue; }
            if(pos.distToCenterSqr(camera)>48*48 || !event.getFrustum().isVisible(new AABB(pos).expandTowards(0,.7,0))) continue;
            pose.pushPose();
            try {
                pose.translate(pos.getX()-camera.x,pos.getY()-camera.y,pos.getZ()-camera.z);
                double surface=state.is(Blocks.WATER_CAULDRON) ? (6+3*state.getValue(LayeredCauldronBlock.LEVEL))/16.0 : .4;
                var visual=entry.getValue(); int light=LevelRenderer.getLightColor(level,pos);
                float time=(level.getGameTime()%24000)+event.getPartialTick();
                float angle=visual.motion().angle(level.getGameTime(),event.getPartialTick());
                if(state.is(Blocks.WATER_CAULDRON)) for(int i=0;i<visual.items().size();i++) {
                    if(visual.items().get(i).isEmpty()) continue;
                    var center=CauldronIngredientLayout.position(pos,visual.items(),i,surface,angle);
                    pose.pushPose();
                    try {
                        pose.translate(center.x-pos.getX()-.5,0,center.z-pos.getZ()-.5);
                        renderItem(pose,buffers,visual.items().get(i),level,light,surface+.02,time);
                    } finally { pose.popPose(); }
                }
                if(visual.rod()) renderStirrer(pose,buffers,level,light,surface,angle);
                rendered=true;
            } finally { pose.popPose(); }
        }
        if(rendered) buffers.endBatch();
    }
}
