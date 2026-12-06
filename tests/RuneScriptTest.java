import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import the_four_primitives_and_weapons.rune.RuneScript;

public final class RuneScriptTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void rejects(String source) {
        try {
            RuneScript.compile(source);
            throw new AssertionError("Accepted invalid source: " + source);
        } catch (IllegalArgumentException expected) { }
    }

    public static void main(String[] args) throws Exception {
        var standard = RuneScript.compile(Files.readString(Path.of(
                "src/main/resources/data/the_four_primitives_and_weapons/rune/on_hit.lisp")));
        check(standard.onHit(false).equals(new RuneScript.Effect(1, 100, false)), "Dry hit soaks");
        check(standard.onHit(true).equals(new RuneScript.Effect(1.5, 0, true)), "Wet hit discharges");
        check(standard.onHit(false).equals(RuneScript.defaults().onHit(false)), "Packaged default agrees");
        var custom = RuneScript.compile("; comment\n(on-hit (if (wet? target) (soak 1) (discharge 4))) ; end");
        check(custom.onHit(true).wetTicks() == 1, "Branches follow the script, not hardcoded wet behavior");
        check(custom.onHit(false).damageScale() == 4, "Upper multiplier boundary");
        check(standard.onHit(true).damageScale() == 1.5, "Scripts remain isolated");
        check(RuneScript.compile("(on-hit (soak 1200))").onHit(true).wetTicks() == 1200, "Upper tick boundary");
        check(RuneScript.compile("(on-hit (discharge 0))").onHit(false).damageScale() == 0, "Zero multiplier allowed");
        var nested = RuneScript.compile("(on-hit (if (wet? target) (if (wet? target) (discharge 2) (soak 2)) (soak 3)))");
        check(nested.onHit(true).damageScale() == 2 && nested.onHit(false).wetTicks() == 3, "Nested conditions");
        for (int i = 0; i < 10000; i++) {
            boolean wet = i % 2 == 0;
            check(standard.onHit(wet).discharge() == wet, "Successive hits must use current sensor");
        }
        for (String source : List.of("", "(on-hit)", "(on-hit (soak 1) (soak 2))",
                "(on-hit (soak 1)) (on-hit (soak 2))", "(on-hit (soak 1)", ")",
                "(on-hit (soak 0))", "(on-hit (soak 1201))", "(on-hit (soak 1.5))",
                "(on-hit (discharge -1))", "(on-hit (discharge 4.1))", "(on-hit (discharge 1.0e309))",
                "(on-hit (discharge true))", "(on-hit (discharge \"2\"))", "(on-hit unknown)",
                "(on-hit (define damage 2))", "(on-hit (unknown 1))", "(on-hit (soak (+ 1 2)))",
                "(on-hit (if (wet? owner) (soak 1) (soak 2)))",
                "(on-hit (if true (soak 1) (soak 2)))",
                "(on-hit (if (wet? target) (soak 1) (unknown 2)))")) rejects(source);
        rejects(";" + "a".repeat(RuneScript.MAX_SOURCE_BYTES));
        rejects("(".repeat(33) + ")".repeat(33));
        rejects("(soak 1) ".repeat(129));
        System.out.println("Rune DSL: defaults, branches, isolation, 10000 sensor changes, bounds and invalid syntax passed.");
    }
}
