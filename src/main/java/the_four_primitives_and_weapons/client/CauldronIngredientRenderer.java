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

/** Client-only visual items; no item entities or extra server tickers are created. */
public final class CauldronIngredientRenderer {
    private static final Map<BlockPos, ItemStack> ITEMS = new HashMap<>();
    public static void apply(CauldronIngredientSync.Snapshot message) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(message.dimension())) return;
        if (message.replace()) clearChunk(message.chunkX(), message.chunkZ());
        for (var entry : message.entries()) {
            var pos = BlockPos.of(entry.pos());
            var item = ForgeRegistries.ITEMS.getValue(entry.item());
            if (item == null || item == Items.AIR) ITEMS.remove(pos);
            else ITEMS.put(pos, new ItemStack(item));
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
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || ITEMS.isEmpty()) return;
        var mc = Minecraft.getInstance(); var level = mc.level;
        if (level == null) return;
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack(); var buffers = mc.renderBuffers().bufferSource();
        boolean rendered = false;
        for (var iterator = ITEMS.entrySet().iterator(); iterator.hasNext();) {
            var entry = iterator.next(); var pos = entry.getKey();
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (!state.is(Blocks.WATER_CAULDRON)) { iterator.remove(); continue; }
            if (pos.distToCenterSqr(camera) > 48 * 48 || !event.getFrustum().isVisible(new AABB(pos))) continue;
            pose.pushPose();
            try {
                pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
                double surface = (6 + 3 * state.getValue(LayeredCauldronBlock.LEVEL)) / 16.0;
                renderItem(pose, buffers, entry.getValue(), level, LevelRenderer.getLightColor(level, pos),
                        surface + .02, (level.getGameTime() % 24000) + event.getPartialTick());
                rendered = true;
            } finally { pose.popPose(); }
        }
        if (rendered) buffers.endBatch();
    }
}
