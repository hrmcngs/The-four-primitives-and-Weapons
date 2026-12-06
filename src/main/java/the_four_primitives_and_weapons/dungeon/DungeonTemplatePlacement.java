package the_four_primitives_and_weapons.dungeon;

import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public final class DungeonTemplatePlacement {
    private static final ResourceLocation CATALOG = new ResourceLocation("the_four_primitives_and_weapons", "dungeon/rooms.json");
    public record Plan(List<StructureTemplate> templates, DungeonLayoutScript.Layout layout,
                       List<DungeonTemplatePlan.Piece> pieces) {}

    public static Plan plan(ServerLevel level, long seed, BlockPos anchor) throws java.io.IOException {
        var resource = level.getServer().getResourceManager().getResource(CATALOG)
                .orElseThrow(() -> new IllegalArgumentException("Missing " + CATALOG));
        List<StructureTemplate> templates = new ArrayList<>();
        List<DungeonLayoutScript.Shape> shapes = new ArrayList<>();
        List<Integer> heights = new ArrayList<>();
        try (var input = resource.open()) {
            byte[] bytes = input.readNBytes(8193);
            if (bytes.length > 8192) throw new IllegalArgumentException("Room catalog exceeds 8 KiB");
            var ids = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("templates");
            if (ids == null || ids.isEmpty() || ids.size() > 32) throw new IllegalArgumentException("Catalog requires 1..32 templates");
            for (var entry : ids) {
                var id = new ResourceLocation(entry.getAsString());
                StructureTemplate template = level.getStructureManager().get(id)
                        .orElseThrow(() -> new IllegalArgumentException("Missing NBT: " + id));
                var size = template.getSize();
                shapes.add(new DungeonLayoutScript.Shape(size.getX(), size.getZ()));
                heights.add(size.getY());
                templates.add(template);
            }
        }
        var layout = DungeonLayoutReload.current().generate(seed, shapes);
        var pieces = DungeonTemplatePlan.create(layout, heights, anchor.getX(), anchor.getY(), anchor.getZ());
        return new Plan(List.copyOf(templates), layout, pieces);
    }

    public static int place(ServerLevel level, Plan plan) {
        // Check the entire plan before the first write; never load distant chunks for this command.
        for (var piece : plan.pieces()) {
            var box = piece.box();
            if (box.minY() < level.getMinBuildHeight() || box.maxY() >= level.getMaxBuildHeight())
                throw new IllegalArgumentException("Plan exceeds world build height");
            for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++)
                for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++)
                    if (!level.hasChunk(cx, cz)) throw new IllegalArgumentException("Plan contains unloaded chunks");
            for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
                if (!level.getWorldBorder().isWithinBounds(pos) || !level.getBlockState(pos).isAir())
                    throw new IllegalArgumentException("Plan requires empty space inside world border: " + pos.toShortString());
            }
        }
        int index = 0;
        for (var piece : plan.pieces()) {
            var box = piece.box();
            if (piece.templateIndex() >= 0) {
                BlockPos origin = new BlockPos(box.minX(), box.minY(), box.minZ());
                var settings = new StructurePlaceSettings().setIgnoreEntities(true)
                        .addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK);
                if (!plan.templates().get(piece.templateIndex()).placeInWorld(level, origin, origin, settings,
                        RandomSource.create(plan.layout().seed() + index), 3)) {
                    throw new IllegalArgumentException("Template placement failed; earlier pieces may already be placed");
                }
            } else {
                for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
                    boolean side = piece.corridorAlongX()
                            ? pos.getZ() == box.minZ() || pos.getZ() == box.maxZ()
                            : pos.getX() == box.minX() || pos.getX() == box.maxX();
                    if (side || pos.getY() == box.minY() || pos.getY() == box.maxY())
                        level.setBlock(pos, Blocks.STONE_BRICKS.defaultBlockState(), 3);
                }
            }
            index++;
        }
        return plan.layout().rooms().size();
    }
    private DungeonTemplatePlacement() {}
}
