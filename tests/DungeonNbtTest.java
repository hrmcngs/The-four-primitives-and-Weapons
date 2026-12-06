import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

/** Read the example structures with Minecraft's actual NBT decoder, not a custom decoder. */
public final class DungeonNbtTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) throws Exception {
        for (String name : List.of("square", "cross")) {
            try (var input = Files.newInputStream(Path.of("src/main/resources/data/the_four_primitives_and_weapons/structures/dungeon/" + name + ".nbt"))) {
                var root = NbtIo.readCompressed(input);
                var size = root.getList("size", Tag.TAG_INT);
                int xSize = size.getInt(0), ySize = size.getInt(1), zSize = size.getInt(2);
                check(xSize == (name.equals("square") ? 9 : 13) && ySize == 6 && zSize == xSize, "Template size");
                var palette = root.getList("palette", Tag.TAG_COMPOUND);
                var blocks = root.getList("blocks", Tag.TAG_COMPOUND);
                Map<String, String> states = new HashMap<>();
                for (int i = 0; i < blocks.size(); i++) {
                    var block = blocks.getCompound(i);
                    var pos = block.getList("pos", Tag.TAG_INT);
                    String key = pos.getInt(0) + "," + pos.getInt(1) + "," + pos.getInt(2);
                    check(states.put(key, palette.getCompound(block.getInt("state")).getString("Name")) == null, "Unique block position");
                }
                check(states.size() == xSize * ySize * zSize, "Every bounding-box cell is explicit");
                int cx = xSize / 2, cz = zSize / 2;
                for (int offset = -1; offset <= 1; offset++) for (int y = 1; y <= 3; y++) {
                    for (String key : List.of("0,"+y+","+(cz+offset), (xSize-1)+","+y+","+(cz+offset),
                            (cx+offset)+","+y+",0", (cx+offset)+","+y+","+(zSize-1))) {
                        check("minecraft:air".equals(states.get(key)), "Open 3x3 connector: " + key);
                    }
                }
                check("minecraft:sea_lantern".equals(states.get(cx+",0,"+cz)), "Interior floor light");
                check(root.getList("entities", Tag.TAG_COMPOUND).isEmpty(), "Examples contain no entities");
                System.out.println(name + ": Minecraft NBT decoding, dimensions, four entrances and interior passed");
            }
        }
    }
}
