package the_four_primitives_and_weapons.surface;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public final class SurfacePlacement {
    public record Plan(StructureTemplate template, BlockPos origin, List<Integer> heights,
                       int width, int depth, int height, TerrainRules.Result decision, List<Integer> foundationDepths) {}

    public static Plan plan(WorldGenLevel level, SurfaceBuildings.Definition definition, int centerX, int centerZ,
                            double roll, boolean worldgen) {
        if (!definition.dimension().equals(level.getLevel().dimension().location()))
            throw new IllegalArgumentException("Building is not enabled in this dimension");
        var template = level.getLevel().getStructureManager().get(definition.template())
                .orElseThrow(() -> new IllegalArgumentException("Missing building NBT: " + definition.template()));
        var size = template.getSize();
        int width = size.getX(), depth = size.getZ(), height = size.getY();
        if (width < 1 || width > 15 || depth < 1 || depth > 15 || height < 1 || height > 48
                || (long) width * depth * height > 16384)
            throw new IllegalArgumentException("Building limit: X/Z 1..15, height 1..48, volume <=16384");
        int x = centerX - width / 2, z = centerZ - depth / 2;
        for (int cx = x >> 4; cx <= (x + width - 1) >> 4; cx++)
            for (int cz = z >> 4; cz <= (z + depth - 1) >> 4; cz++)
                if (!level.hasChunk(cx, cz)) throw new IllegalArgumentException("Building requires loaded chunks");
        if (worldgen && ((x >> 4) != ((x + width - 1) >> 4) || (z >> 4) != ((z + depth - 1) >> 4)))
            throw new IllegalArgumentException("Natural building must fit within the generating chunk");
        List<Integer> heights = new ArrayList<>();
        for (int dz = 0; dz < depth; dz++) for (int dx = 0; dx < width; dx++) {
            int top = level.getHeight(worldgen ? Heightmap.Types.WORLD_SURFACE_WG : Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz);
            BlockPos ground = new BlockPos(x + dx, top - 1, z + dz);
            var state = level.getBlockState(ground);
            if (!state.getFluidState().isEmpty() || state.hasBlockEntity() || !state.isFaceSturdy(level, ground, Direction.UP)) {
                String reason = !state.getFluidState().isEmpty() ? "水・液体があります"
                        : state.hasBlockEntity() ? "地面に既存の設備があります" : "建物を支えられないブロックです";
                throw new IllegalArgumentException("足元の確認: " + ground.toShortString() + " / "
                        + BuiltInRegistries.BLOCK.getKey(state.getBlock()) + " / " + reason);
            }
            heights.add(top);
        }
        var decision = definition.rules().evaluate(heights, width, depth, roll);
        var supports = definition.rules().foundationDepths(decision.floorY(), heights);
        return new Plan(template, new BlockPos(x, decision.floorY(), z), List.copyOf(heights), width, depth, height, decision, supports);
    }

    public static void validate(WorldGenLevel level, Plan plan) {
        if (!plan.decision().fits()) {
            var ground = plan.heights().stream().mapToInt(Integer::intValue).summaryStatistics();
            throw new IllegalArgumentException("Lispの地形条件に不適合です。足元Y=" + ground.getMin() + "〜" + ground.getMax()
                    + "、高低差=" + (ground.getMax() - ground.getMin()) + "。設定したfitsの式を確認してください。");
        }
        int y = plan.origin().getY();
        if (y < level.getMinBuildHeight() || y + plan.height() > level.getMaxBuildHeight())
            throw new IllegalArgumentException("Building exceeds world height");
        for (int dz = 0; dz < plan.depth(); dz++) for (int dx = 0; dx < plan.width(); dx++) {
            int groundY = plan.heights().get(dz * plan.width() + dx);
            int support = plan.foundationDepths().get(dz * plan.width() + dx);
            if (support < 0 || support > 8 || y - support != groundY)
                throw new IllegalArgumentException("Foundation must fill only the terrain gap");
            for (int py = groundY; py < y + plan.height(); py++) {
                BlockPos pos = plan.origin().offset(dx, py - y, dz);
                var state = level.getBlockState(pos);
                if (!level.getLevel().getWorldBorder().isWithinBounds(pos))
                    throw new IllegalArgumentException("配置範囲がワールド境界の外です: " + pos.toShortString());
                if (state.hasBlockEntity() || !state.getFluidState().isEmpty() || (!state.isAir() && !state.canBeReplaced()))
                    throw new IllegalArgumentException("建物・土台の範囲に障害物があります: " + pos.toShortString()
                            + " / " + BuiltInRegistries.BLOCK.getKey(state.getBlock()));
            }
        }
    }

    public static boolean place(WorldGenLevel level, Plan plan, RandomSource random) {
        validate(level, plan);
        var settings = new StructurePlaceSettings().setIgnoreEntities(true).addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK);
        // Place the NBT before support fill, so a failed template doesn't leave just its foundation.
        if (!plan.template().placeInWorld(level, plan.origin(), plan.origin(), settings, random, 2)) return false;
        for (int dz = 0; dz < plan.depth(); dz++) for (int dx = 0; dx < plan.width(); dx++) {
            int bottom = plan.origin().getY() - plan.foundationDepths().get(dz * plan.width() + dx);
            for (int y = bottom; y < plan.origin().getY(); y++) {
                level.setBlock(new BlockPos(plan.origin().getX() + dx, y, plan.origin().getZ() + dz), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            }
        }
        return true;
    }
    private SurfacePlacement() {}
}
