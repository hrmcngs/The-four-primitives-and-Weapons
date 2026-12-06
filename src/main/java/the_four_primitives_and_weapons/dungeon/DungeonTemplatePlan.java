package the_four_primitives_and_weapons.dungeon;

import java.util.ArrayList;
import java.util.List;

/** Pure coordinates, independent of Minecraft terrain. Anchor is the entrance room's floor center. */
public final class DungeonTemplatePlan {
    public record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public long volume() { return (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1); }
    }
    public record Piece(int templateIndex, Box box, boolean corridorAlongX) {} // -1 means generated corridor

    public static List<Piece> create(DungeonLayoutScript.Layout layout, List<Integer> heights, int x, int y, int z) {
        List<Piece> pieces = new ArrayList<>();
        for (var room : layout.rooms()) {
            int height = heights.get(room.templateIndex());
            if (height < 5 || height > 12) throw new IllegalArgumentException("NBT room height must be 5..12");
            int cx = Math.addExact(x, room.cell().x() * DungeonLayoutScript.CELL_SIZE);
            int cz = Math.addExact(z, room.cell().z() * DungeonLayoutScript.CELL_SIZE);
            pieces.add(new Piece(room.templateIndex(), new Box(cx - room.width()/2, y, cz - room.depth()/2,
                    cx + room.width()/2, Math.addExact(y, height - 1), cz + room.depth()/2), false));
            if (room.parent() < 0) continue;
            var parent = layout.rooms().get(room.parent());
            int px = Math.addExact(x, parent.cell().x() * DungeonLayoutScript.CELL_SIZE);
            int pz = Math.addExact(z, parent.cell().z() * DungeonLayoutScript.CELL_SIZE);
            Box corridor;
            if (cx != px) {
                int left = cx < px ? cx + room.width()/2 + 1 : px + parent.width()/2 + 1;
                int right = cx < px ? px - parent.width()/2 - 1 : cx - room.width()/2 - 1;
                corridor = new Box(left, y, cz - 2, right, y + 4, cz + 2);
            } else {
                int near = cz < pz ? cz + room.depth()/2 + 1 : pz + parent.depth()/2 + 1;
                int far = cz < pz ? pz - parent.depth()/2 - 1 : cz - room.depth()/2 - 1;
                corridor = new Box(cx - 2, y, near, cx + 2, y + 4, far);
            }
            pieces.add(new Piece(-1, corridor, cx != px));
        }
        if (pieces.stream().mapToLong(p -> p.box().volume()).sum() > 32768)
            throw new IllegalArgumentException("Plan exceeds 32768 block cells; reduce room-count");
        return List.copyOf(pieces);
    }
    private DungeonTemplatePlan() {}
}
