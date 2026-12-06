import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import the_four_primitives_and_weapons.dungeon.DungeonLayoutScript;
import the_four_primitives_and_weapons.dungeon.DungeonTemplatePlan;

public final class DungeonLayoutScriptTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    private static void rejects(String source) {
        try {
            DungeonLayoutScript.compile(source).generate(123);
            throw new AssertionError("Accepted invalid rules: " + source);
        } catch (IllegalArgumentException expected) { }
    }
    private static void rejectsAction(Runnable action) {
        try {
            action.run();
            throw new AssertionError("Expected invalid template plan to fail");
        } catch (IllegalArgumentException expected) { }
    }
    private static void verify(DungeonLayoutScript.Layout layout, int count) {
        check(layout.rooms().size() == count, "Requested room count");
        Set<DungeonLayoutScript.Cell> cells = new HashSet<>();
        for (int i = 0; i < count; i++) {
            var room = layout.rooms().get(i);
            check(cells.add(room.cell()), "No overlapping cells");
            check(room.width() >= 3 && room.width() <= 13 && room.depth() >= 3 && room.depth() <= 13,
                    "Room fits inside its 16-block cell");
            if (i == 0) check(room.parent() == -1, "Entrance has no parent");
            else {
                check(room.parent() >= 0 && room.parent() < i, "Parent already exists: connected, acyclic graph");
                var parent = layout.rooms().get(room.parent()).cell();
                check(Math.abs(parent.x() - room.cell().x()) + Math.abs(parent.z() - room.cell().z()) == 1,
                        "Parent is an adjacent cell");
            }
        }
    }
    public static void main(String[] args) throws Exception {
        String source = Files.readString(Path.of("src/main/resources/data/the_four_primitives_and_weapons/dungeon/layout.lisp"));
        var script = DungeonLayoutScript.compile(source);
        var first = script.generate(42);
        verify(first, 12);
        verify(DungeonLayoutScript.compile(source.replace("room-count 12", "room-count 1")).generate(0), 1);
        check(first.equals(script.generate(42)), "Same seed reproduces entire layout");
        check(!first.rooms().equals(script.generate(43).rooms()), "Different seed changes layout");
        script.generate(999);
        check(first.equals(script.generate(42)), "Another generation cannot advance this seed's random state");
        check(first.equals(DungeonLayoutScript.compile(DungeonLayoutScript.DEFAULT_SOURCE).generate(42)), "Packaged defaults agree");
        var large = DungeonLayoutScript.compile(source.replace("room-count 12", "room-count 64"));
        for (long seed = 0; seed < 1000; seed++) verify(large.generate(seed), 64);
        verify(large.generate(Long.MIN_VALUE), 64);
        verify(large.generate(Long.MAX_VALUE), 64);
        var ordered = DungeonLayoutScript.compile(source.replace("(rand-int 0 (- frontier-count 1))", "0")
                .replace("(+ 5 (* 2 (rand-int 0 3)))", "(if (= room-index 0) 13 3)"));
        check(ordered.generate(1).rooms().get(0).width() == 13, "Lisp conditions control room dimensions");
        check(ordered.generate(1).rooms().get(1).width() == 3, "Current room index is available");
        var shapes = List.of(new DungeonLayoutScript.Shape(9, 9), new DungeonLayoutScript.Shape(13, 13));
        Set<Integer> selected = new HashSet<>();
        for (int seed = 0; seed < 100; seed++) {
            var nbtLayout = script.generate(seed, shapes);
            verify(nbtLayout, 12);
            check(nbtLayout.equals(script.generate(seed, shapes)), "NBT selection is deterministic");
            for (var room : nbtLayout.rooms()) {
                selected.add(room.templateIndex());
                check(room.width() == shapes.get(room.templateIndex()).width()
                        && room.depth() == shapes.get(room.templateIndex()).depth(), "NBT actual dimensions replace random dimensions");
            }
            var pieces = DungeonTemplatePlan.create(nbtLayout, List.of(6, 6), 100, 80, -100);
            check(pieces.size() == 23, "One template per room and one corridor per parent edge");
            for (var piece : pieces) check(piece.box().volume() > 0, "Every piece has positive volume");
        }
        check(selected.size() == 2, "Lisp chooses both NBT templates");
        rejectsAction(() -> new DungeonLayoutScript.Shape(8, 9));
        rejectsAction(() -> script.generate(0, Collections.nCopies(33, shapes.get(0))));
        rejectsAction(() -> DungeonLayoutScript.compile(source.replace(
                "(rand-int 0 (- template-count 1))", "template-count")).generate(0, shapes));
        var nbtLayout = script.generate(0, shapes);
        rejectsAction(() -> DungeonTemplatePlan.create(nbtLayout, List.of(4, 6), 0, 0, 0));
        var oversized = large.generate(0, List.of(new DungeonLayoutScript.Shape(13, 13)));
        rejectsAction(() -> DungeonTemplatePlan.create(oversized, List.of(12), 0, 0, 0));
        int[][] directions = {{1,0},{-1,0},{0,1},{0,-1}};
        for (int[] direction : directions) {
            var pair = new DungeonLayoutScript.Layout(1, List.of(
                    new DungeonLayoutScript.Room(new DungeonLayoutScript.Cell(0,0),9,9,-1,0),
                    new DungeonLayoutScript.Room(new DungeonLayoutScript.Cell(direction[0],direction[1]),9,9,0,0)));
            var corridor = DungeonTemplatePlan.create(pair, List.of(6), 0, 20, 0).get(2);
            check(corridor.templateIndex() == -1 && corridor.corridorAlongX() == (direction[0] != 0), "Corridor axis");
            var box = corridor.box();
            check(box.minY() == 20 && box.maxY() == 24, "Corridor floor and three-block clear height");
            check(box.volume() == 7 * 5 * 5, "Corridor joins both room exteriors in every direction");
        }
        for (String invalid : List.of("", "(define room-count 0)", source + "(define room-count 2)",
                source + "(rule next-cell 0)", source.replace("room-count 12", "room-count 65"),
                source.replace("room-count 12", "room-count 1.5"), source + ")", source + "(",
                source.replace("rand-int", "random"), source.replace("frontier-count", "unknown"),
                source.replace("(+ 5 (* 2 (rand-int 0 3)))", "14"),
                source.replace("(+ 5 (* 2 (rand-int 0 3)))", "(/ 7 2)"),
                source.replace("(rand-int 0 (- frontier-count 1))", "frontier-count"),
                source.replace("(rand-int 0 3)", "(rand-int 3 0)"),
                source.replace("(+ 5 (* 2 (rand-int 0 3)))", "(* 1.0e308 1.0e308)"),
                "(".repeat(33) + ")".repeat(33), ";" + "a".repeat(8192))) rejects(invalid);
        System.out.println("Dungeon Lisp: reproducibility, seed isolation, 1000 x 64 connected nonoverlapping rooms, bounds and malformed rules passed.");
        for (int i = 0; i < first.rooms().size(); i++) System.out.println(i + ": " + first.rooms().get(i));
    }
}
