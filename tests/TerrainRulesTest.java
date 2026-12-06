import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import the_four_primitives_and_weapons.surface.TerrainRules;

public final class TerrainRulesTest {
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private static void rejects(Runnable action) {
        try { action.run(); throw new AssertionError("Invalid terrain rule/input accepted"); }
        catch (IllegalArgumentException expected) { }
    }
    public static void main(String[] args) throws Exception {
        String source = Files.readString(Path.of("src/main/resources/data/the_four_primitives_and_weapons/terrain/default.lisp"));
        var rules = TerrainRules.compile(source);
        check(rules.evaluate(List.of(64), 1, 1, 0).equals(new TerrainRules.Result(true, true, 64)), "Flat terrain");
        check(rules.evaluate(List.of(60, 64), 2, 1, .02).equals(new TerrainRules.Result(true, false, 64)), "Slope/chance boundaries");
        check(!rules.evaluate(List.of(60, 65), 2, 1, .01).fits(), "Cliff rejected by Lisp");
        check(rules.evaluate(List.of(-60, -58), 2, 1, .01).floorY() == -58, "Negative elevations");
        check(rules.foundationDepths(64, List.of(64, 64, 64)).equals(List.of(0, 0, 0)), "Flat ground adds no foundation");
        check(rules.foundationDepths(67, List.of(64, 65, 67)).equals(List.of(3, 2, 0)), "Slope fills only each missing height");
        check(rules.foundationDepths(67, List.of(64, 66, 65, 67)).equals(List.of(3, 1, 2, 0)), "Two-dimensional stepped terrain");
        check(rules.foundationDepths(-58, List.of(-60, -58)).equals(List.of(2, 0)), "Foundation supports negative elevations");
        check(rules.foundationDepths(68, List.of(60, 68)).equals(List.of(8, 0)), "Maximum support depth boundary");
        var legacy = TerrainRules.compile(source.replace("(rule foundation-depth (max 0 (- floor-y ground-y)))", ""));
        check(legacy.foundationDepths(67, List.of(64, 67)).equals(List.of(3, 0)), "Older rules keep gap-only support behavior");
        var tooDeep = TerrainRules.compile(source.replace("(max 0 (- floor-y ground-y))", "(+ 1 (- floor-y ground-y))"));
        rejects(() -> tooDeep.foundationDepths(64, List.of(64)));
        var floating = TerrainRules.compile(source.replace("(max 0 (- floor-y ground-y))", "0"));
        rejects(() -> floating.foundationDepths(67, List.of(64)));
        rejects(() -> rules.foundationDepths(69, List.of(60)));
        rejects(() -> rules.foundationDepths(63, List.of(64)));
        var samples = new ArrayList<>(List.of(66, 64, 65));
        var original = List.copyOf(samples);
        rules.evaluate(samples, 3, 1, .5);
        check(samples.equals(original), "Sorting does not mutate caller samples");
        var custom = TerrainRules.compile(source.replace("(<= spread 4)", "(and (<= spread 8) (> width 1))")
                .replace("(rule floor-y high)", "(rule floor-y (+ high 2))"));
        check(custom.evaluate(List.of(60, 65), 2, 1, .5).equals(new TerrainRules.Result(true, false, 67)), "Custom fit/floor math");
        check(rules.evaluate(List.of(60, 65), 2, 1, .5).floorY() == 65, "Rule instances isolated");
        var statistics = TerrainRules.compile("""
                (define ordered (sort heights))
                (define median (nth (floor (/ (length ordered) 2)) ordered))
                (define mean (/ (sum heights) (length heights)))
                (rule fits (<= mean median))
                (rule floor-y (ceil median))
                (rule spawn (not (> roll 0.5)))
                """);
        check(statistics.evaluate(List.of(60, 63, 64), 3, 1, .5).equals(new TerrainRules.Result(true, true, 63)), "Median/mean expressions");
        Random random = new Random(123);
        for (int i = 0; i < 1000; i++) {
            List<Integer> heights = new ArrayList<>();
            int base = random.nextInt(200) - 100;
            int amplitude = random.nextInt(10);
            for (int j = 0; j < 225; j++) heights.add(base + random.nextInt(amplitude + 1));
            double roll = random.nextDouble();
            var result = rules.evaluate(heights, 15, 15, roll);
            check(result.floorY() == Collections.max(heights), "Lisp maximum matches expected floor");
            check(result.fits() == (Collections.max(heights) - Collections.min(heights) <= 4), "Lisp spread");
            check(result.spawn() == (roll < .02), "Lisp probability");
        }
        check(rules.evaluate(List.of(64), 1, 1, 0).equals(TerrainRules.compile(TerrainRules.DEFAULT_SOURCE).evaluate(List.of(64), 1, 1, 0)), "Packaged defaults");
        for (String invalid : List.of("", source + ")", source + "(", source + "(rule fits true)",
                source.replace("spread 4", "missing 4"), source.replace("(sort heights)", "(unknown heights)"),
                source.replace("(nth 0 ordered)", "(nth 0)"), "(".repeat(33) + ")".repeat(33),
                ";" + "a".repeat(8192), source + "(define heights 1)")) rejects(() -> TerrainRules.compile(invalid));
        for (String invalid : List.of(source.replace("(rule floor-y high)", "(rule floor-y true)"),
                source.replace("(rule fits (<= spread 4))", "(rule fits 1)"),
                source.replace("(rule floor-y high)", "(rule floor-y 1.5)"),
                source.replace("(nth 0 ordered)", "(nth 99 ordered)"),
                source.replace("(rule floor-y high)", "(rule floor-y (* 1.0e308 1.0e308))")))
            rejects(() -> TerrainRules.compile(invalid).evaluate(List.of(64), 1, 1, 0));
        rejects(() -> rules.evaluate(List.of(), 1, 1, 0));
        rejects(() -> rules.evaluate(List.of(64), 16, 1, 0));
        rejects(() -> rules.evaluate(List.of(64), 1, 1, Double.NaN));
        rejects(() -> rules.evaluate(List.of(64), 1, 1, 1));
        rejects(() -> rules.evaluate(List.of(5000), 1, 1, 0));
        System.out.println("Terrain Lisp: flat/sloped/cliff sites, 1000 height fields, statistics, bounds and invalid formulas passed");
    }
}
