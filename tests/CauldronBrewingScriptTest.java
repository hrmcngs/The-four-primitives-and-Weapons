import java.nio.file.*;
import the_four_primitives_and_weapons.brewing.CauldronBrewingScript;

public final class CauldronBrewingScriptTest {
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
    private static void rejects(String source) {
        try { CauldronBrewingScript.compile(source); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Unexpectedly accepted: " + source);
    }
    public static void main(String[] args) throws Exception {
        String source = Files.readString(Path.of("src/main/resources/data/the_four_primitives_and_weapons/brewing/cauldron.lisp"));
        var script = CauldronBrewingScript.compile(source);
        check("minecraft:swiftness".equals(script.result("minecraft:awkward", "minecraft:sugar")), "Awkward + sugar");
        check("minecraft:strong_strength".equals(script.result("minecraft:strength", "minecraft:glowstone_dust")), "Strength upgrade");
        check(script.result("minecraft:awkward", "minecraft:dirt") == null, "Unknown ingredient must not react");
        check(script.result("minecraft:swiftness", "minecraft:sugar") == null, "Order and input potion matter");
        check(script.recipe("minecraft:awkward", "minecraft:blaze_rod").heat() == 2, "High-heat recipe");
        check(script.recipe("minecraft:awkward", "minecraft:sugar").heat() == 1, "Legacy recipes default to normal heat");
        String row = "(recipe \"minecraft:awkward\" \"minecraft:sugar\" \"minecraft:swiftness\")";
        rejects("(cauldron-brewing " + row + row + ")");
        rejects("(cauldron-brewing) (cauldron-brewing)");
        rejects("(cauldron-brewing " + row);
        rejects("(cauldron-brewing (unknown))");
        rejects("(cauldron-brewing (recipe minecraft:awkward \"minecraft:sugar\" \"minecraft:swiftness\"))");
        rejects("(cauldron-brewing (recipe \"minecraft:Awkward\" \"minecraft:sugar\" \"minecraft:swiftness\"))");
        rejects("(cauldron-brewing (recipe \"minecraft:awkward\" \"minecraft:sugar\" \"minecraft:swiftness\" 3))");
        rejects("(cauldron-brewing (recipe \"minecraft:awkward\" \"minecraft:sugar\" \"minecraft:swiftness\" 1.5))");
        rejects("(cauldron-brewing " + "(".repeat(10) + ")".repeat(10) + ")");
        rejects(";" + "a".repeat(CauldronBrewingScript.MAX_BYTES));
        rejects("(cauldron-brewing (recipe \"unclosed))");
        check(CauldronBrewingScript.compile("; comments\n(cauldron-brewing)\n").recipes().isEmpty(), "Empty pack is valid");
        System.out.println("PASS brewing Lisp recipes, sequencing, duplicates, malformed inputs and resource limits");
    }
}
