import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;

/** Developer tool: use Minecraft's NBT writer to create the two example rooms. */
public final class GenerateDungeonTemplates {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Expected project directory");
        Path project = Path.of(args[0]);
        SharedConstants.tryDetectVersion();
        build(project, "square", 9, false);
        build(project, "cross", 13, true);
    }

    private static void build(Path project, String name, int size, boolean cross) throws Exception {
        int height = 6;
        int center = size / 2;
        ListTag palette = new ListTag();
        for (String block : List.of("air", "stone_bricks", "mossy_stone_bricks", "sea_lantern", "chiseled_stone_bricks")) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Name", "minecraft:" + block);
            palette.add(entry);
        }
        ListTag blocks = new ListTag();
        for (int y = 0; y < height; y++) for (int z = 0; z < size; z++) for (int x = 0; x < size; x++) {
            int state = 0;
            if (inside(x, z, size, cross)) {
                boolean wall = !inside(x + 1, z, size, cross) || !inside(x - 1, z, size, cross)
                        || !inside(x, z + 1, size, cross) || !inside(x, z - 1, size, cross);
                if (y == 0 || y == height - 1 || wall) state = (x + z) % 5 == 0 ? 2 : 1;
                if (y == 0 && x == center && z == center) state = 3;
                if (!cross && Math.abs(x - center) == 2 && Math.abs(z - center) == 2 && y >= 1 && y <= 3) state = 4;
                boolean doorway = ((x == 0 || x == size - 1) && Math.abs(z - center) <= 1)
                        || ((z == 0 || z == size - 1) && Math.abs(x - center) <= 1);
                if (doorway && y >= 1 && y <= 3) state = 0;
            }
            CompoundTag block = new CompoundTag();
            block.put("pos", integers(x, y, z));
            block.putInt("state", state);
            blocks.add(block);
        }
        CompoundTag root = new CompoundTag();
        root.putInt("DataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        root.put("size", integers(size, height, size));
        root.put("palette", palette);
        root.put("blocks", blocks);
        root.put("entities", new ListTag());
        Path output = project.resolve("src/main/resources/data/the_four_primitives_and_weapons/structures/dungeon").resolve(name + ".nbt");
        Files.createDirectories(output.getParent());
        try (var stream = Files.newOutputStream(output)) {
            NbtIo.writeCompressed(root, stream);
        }
        System.out.println(name + ": " + size + "x" + height + "x" + size + ", " + blocks.size() + " blocks");
    }

    private static boolean inside(int x, int z, int size, boolean cross) {
        int center = size / 2;
        return x >= 0 && x < size && z >= 0 && z < size
                && (!cross || Math.abs(x - center) <= 2 || Math.abs(z - center) <= 2);
    }

    private static ListTag integers(int... values) {
        ListTag list = new ListTag();
        for (int value : values) list.add(IntTag.valueOf(value));
        return list;
    }
}
