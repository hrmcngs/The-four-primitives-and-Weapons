package the_four_primitives_and_weapons.rune;

import java.util.List;
import the_four_primitives_and_weapons.ai.lisp.LispInterpreter;

/** A tiny Lisp DSL compiled once into a read-only decision tree. No Minecraft dependency. */
public final class RuneScript {
    public static final String DEFAULT_SOURCE = "(on-hit (if (wet? target) (discharge 1.5) (soak 100)))";
    public static final int MAX_SOURCE_BYTES = 8192;

    /** A description of an effect. Evaluating Lisp itself never changes the world. */
    public record Effect(double damageScale, int wetTicks, boolean discharge) {}

    @FunctionalInterface
    private interface Decision {
        Effect choose(boolean wet);
    }

    private final Decision onHit;

    private RuneScript(Decision onHit) {
        this.onHit = onHit;
    }

    public Effect onHit(boolean wet) {
        return onHit.choose(wet);
    }

    public static RuneScript defaults() {
        return compile(DEFAULT_SOURCE);
    }

    public static RuneScript compile(String source) {
        checkStructure(source);
        // The existing parser reads one form. Wrapping in seq lets us reject extra top-level forms.
        Object parsed = new LispInterpreter().parse("(seq\n" + source + "\n)");
        List<?> wrapper = form(parsed, "seq", 1);
        List<?> root = form(wrapper.get(1), "on-hit", 1);
        return new RuneScript(compileDecision(root.get(1)));
    }

    private static Decision compileDecision(Object expression) {
        if (!(expression instanceof List<?> list) || list.isEmpty()) {
            throw new IllegalArgumentException("Expected an effect or if expression");
        }
        if (symbol(list.get(0), "if")) {
            form(list, "if", 3);
            List<?> condition = form(list.get(1), "wet?", 1);
            if (!symbol(condition.get(1), "target")) {
                throw new IllegalArgumentException("wet? requires target");
            }
            Decision whenWet = compileDecision(list.get(2));
            Decision whenDry = compileDecision(list.get(3));
            // Both branches are validated at compile time; only one is selected on a hit.
            return wet -> wet ? whenWet.choose(true) : whenDry.choose(false);
        }
        if (symbol(list.get(0), "soak")) {
            form(list, "soak", 1);
            double ticks = number(list.get(1), 1, 1200);
            if (ticks != Math.floor(ticks)) throw new IllegalArgumentException("soak requires whole ticks");
            Effect effect = new Effect(1, (int) ticks, false);
            return wet -> effect;
        }
        if (symbol(list.get(0), "discharge")) {
            form(list, "discharge", 1);
            Effect effect = new Effect(number(list.get(1), 0, 4), 0, true);
            return wet -> effect;
        }
        throw new IllegalArgumentException("Unknown rune operation: " + list.get(0));
    }

    private static List<?> form(Object value, String operation, int arguments) {
        if (!(value instanceof List<?> list) || list.size() != arguments + 1
                || !symbol(list.get(0), operation)) {
            throw new IllegalArgumentException("Expected (" + operation + ") with " + arguments + " arguments");
        }
        return list;
    }

    private static boolean symbol(Object value, String name) {
        return value instanceof LispInterpreter.Symbol symbol && symbol.name.equals(name);
    }

    private static double number(Object value, double min, double max) {
        if (!(value instanceof Number number) || !Double.isFinite(number.doubleValue())
                || number.doubleValue() < min || number.doubleValue() > max) {
            throw new IllegalArgumentException("Expected number in [" + min + ", " + max + "]");
        }
        return number.doubleValue();
    }

    private static void checkStructure(String source) {
        if (source.length() > MAX_SOURCE_BYTES) throw new IllegalArgumentException("Rune source exceeds limit");
        int depth = 0;
        int forms = 0;
        boolean comment = false;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '\n' || c == '\r') comment = false;
            if (comment) continue;
            if (c == ';') { comment = true; continue; }
            if (c == '"') throw new IllegalArgumentException("Rune expressions do not accept strings");
            if (c == '(') {
                if (++depth > 32 || ++forms > 128) throw new IllegalArgumentException("Rune expression too complex");
            }
            if (c == ')' && --depth < 0) throw new IllegalArgumentException("Unexpected closing parenthesis");
        }
        if (depth != 0) throw new IllegalArgumentException("Unclosed parenthesis");
    }
}
