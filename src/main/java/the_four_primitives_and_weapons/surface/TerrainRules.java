package the_four_primitives_and_weapons.surface;

import java.util.*;
import the_four_primitives_and_weapons.ai.lisp.LispInterpreter;

/** Terrain formulas are Lisp; Java exposes bounded collection operations and raw height samples. */
public final class TerrainRules {
    public static final String DEFAULT_SOURCE = """
            (define ordered (sort heights))
            (define count (length ordered))
            (define low (nth 0 ordered))
            (define high (nth (- count 1) ordered))
            (define spread (- high low))
            (rule fits (<= spread 4))
            (rule floor-y high)
            (rule spawn (< roll 0.02))
            (rule foundation-depth (max 0 (- floor-y ground-y)))
            """;
    private static final Object DEFAULT_FOUNDATION = new LispInterpreter().parse("(max 0 (- floor-y ground-y))");
    public record Result(boolean fits, boolean spawn, int floorY) {}
    private record Binding(String name, Object expression) {}
    private final List<Binding> definitions;
    private final Map<String, Object> rules;

    private TerrainRules(List<Binding> definitions, Map<String, Object> rules) {
        this.definitions = List.copyOf(definitions);
        this.rules = Map.copyOf(rules);
    }

    public static TerrainRules compile(String source) {
        if (source.length() > 8192) throw new IllegalArgumentException("Terrain Lisp exceeds 8 KiB");
        int depth = 0, forms = 0;
        boolean comment = false;
        for (char c : source.toCharArray()) {
            if (c == '\n') comment = false;
            if (comment) continue;
            if (c == ';') { comment = true; continue; }
            if (c == '"') throw new IllegalArgumentException("Terrain formulas do not accept strings");
            if (c == '(' && (++depth > 32 || ++forms > 128)) throw new IllegalArgumentException("Terrain Lisp too complex");
            if (c == ')' && --depth < 0) throw new IllegalArgumentException("Unexpected closing parenthesis");
        }
        if (depth != 0) throw new IllegalArgumentException("Unclosed parenthesis");
        var parsed = new LispInterpreter().parse("(seq\n" + source + "\n)");
        if (!(parsed instanceof List<?> list)) throw new IllegalArgumentException("Expected terrain forms");
        Set<String> names = new HashSet<>(Set.of("heights", "roll", "width", "depth"));
        List<Binding> definitions = new ArrayList<>();
        Map<String, Object> rules = new HashMap<>();
        for (int i = 1; i < list.size(); i++) {
            if (!(list.get(i) instanceof List<?> form) || form.size() != 3
                    || !(form.get(0) instanceof LispInterpreter.Symbol op)
                    || !(form.get(1) instanceof LispInterpreter.Symbol name)) {
                throw new IllegalArgumentException("Expected (define name expression) or (rule name expression)");
            }
            validate(form.get(2), op.name.equals("rule") && name.name.equals("foundation-depth")
                    ? Set.of("floor-y", "ground-y") : names);
            if (op.name.equals("define") && name.name.matches("[a-z][a-z0-9-]*") && names.add(name.name)
                    && definitions.size() < 16) {
                definitions.add(new Binding(name.name, form.get(2)));
            } else if (op.name.equals("rule") && Set.of("fits", "floor-y", "spawn", "foundation-depth").contains(name.name)
                    && !rules.containsKey(name.name)) {
                rules.put(name.name, form.get(2));
            } else throw new IllegalArgumentException("Unknown or duplicate terrain definition: " + name.name);
        }
        if (!rules.keySet().containsAll(Set.of("fits", "floor-y", "spawn")))
            throw new IllegalArgumentException("Terrain rules require fits, floor-y and spawn");
        return new TerrainRules(definitions, rules);
    }

    public Result evaluate(List<Integer> heights, int width, int depth, double roll) {
        if (width < 1 || width > 15 || depth < 1 || depth > 15 || heights.size() != width * depth
                || !Double.isFinite(roll) || roll < 0 || roll >= 1)
            throw new IllegalArgumentException("Invalid terrain samples");
        for (Integer height : heights) if (height == null || height < -4096 || height > 4096)
            throw new IllegalArgumentException("Invalid sampled height");
        LispInterpreter interpreter = new LispInterpreter();
        interpreter.registerFunction("sort", args -> {
            List<Double> sorted = new ArrayList<>(numbers(args.get(0)));
            sorted.sort(Double::compare);
            return List.copyOf(sorted);
        });
        interpreter.registerFunction("length", args -> numbers(args.get(0)).size());
        interpreter.registerFunction("nth", args -> {
            List<Double> values = numbers(args.get(1));
            double index = scalar(args.get(0));
            if (index != Math.rint(index) || index < 0 || index >= values.size())
                throw new IllegalArgumentException("Terrain list index out of range");
            return values.get((int) index);
        });
        interpreter.registerFunction("sum", args -> numbers(args.get(0)).stream().mapToDouble(Double::doubleValue).sum());
        interpreter.registerFunction("floor", args -> Math.floor(scalar(args.get(0))));
        interpreter.registerFunction("ceil", args -> Math.ceil(scalar(args.get(0))));
        Map<String, Object> env = new HashMap<>();
        env.put("heights", List.copyOf(heights)); env.put("width", width); env.put("depth", depth); env.put("roll", roll);
        for (Binding binding : definitions) env.put(binding.name(), interpreter.eval(binding.expression(), env));
        Object fits = interpreter.eval(rules.get("fits"), env);
        Object spawn = interpreter.eval(rules.get("spawn"), env);
        double y = scalar(interpreter.eval(rules.get("floor-y"), env));
        if (!(fits instanceof Boolean allowed) || !(spawn instanceof Boolean generate)
                || y != Math.rint(y) || y < -4096 || y > 4096)
            throw new IllegalArgumentException("Invalid terrain rule result");
        return new Result(allowed, generate, (int) y);
    }

    /** Each column fills only its missing height. Flat ground yields zero extra blocks. */
    public List<Integer> foundationDepths(int floorY, List<Integer> groundHeights) {
        if (floorY < -4096 || floorY > 4096 || groundHeights.isEmpty() || groundHeights.size() > 225)
            throw new IllegalArgumentException("Invalid foundation inputs");
        Object expression = rules.getOrDefault("foundation-depth", DEFAULT_FOUNDATION);
        LispInterpreter interpreter = new LispInterpreter();
        Map<String, Object> env = new HashMap<>();
        env.put("floor-y", floorY);
        List<Integer> depths = new ArrayList<>(groundHeights.size());
        for (Integer groundY : groundHeights) {
            if (groundY == null || groundY < -4096 || groundY > 4096)
                throw new IllegalArgumentException("Invalid foundation ground height");
            env.put("ground-y", groundY);
            double depth = scalar(interpreter.eval(expression, env));
            // Keep the fill above the sampled ground and in contact with both ends.
            // Deeper values would excavate; smaller values would leave a floating base.
            if (depth != Math.rint(depth) || depth < 0 || depth > 8 || floorY - depth != groundY)
                throw new IllegalArgumentException("Foundation must exactly fill the terrain gap, from 0 to 8 blocks");
            depths.add((int) depth);
        }
        return List.copyOf(depths);
    }

    private static double scalar(Object value) {
        if (!(value instanceof Number n) || !Double.isFinite(n.doubleValue()))
            throw new IllegalArgumentException("Expected finite terrain number");
        return n.doubleValue();
    }
    private static List<Double> numbers(Object value) {
        if (!(value instanceof List<?> list) || list.isEmpty() || list.size() > 225)
            throw new IllegalArgumentException("Expected nonempty height list");
        return list.stream().map(TerrainRules::scalar).toList();
    }
    private static void validate(Object value, Set<String> names) {
        if (value instanceof Boolean || value instanceof Number n && Double.isFinite(n.doubleValue())) return;
        if (value instanceof LispInterpreter.Symbol s && names.contains(s.name)) return;
        if (value instanceof List<?> form && !form.isEmpty() && form.get(0) instanceof LispInterpreter.Symbol op) {
            int arity = switch (op.name) {
                case "if" -> 3;
                case "+", "-", "*", "/", "min", "max", "<", ">", "<=", ">=", "=", "nth" -> 2;
                case "sort", "length", "sum", "floor", "ceil", "not" -> 1;
                case "and", "or" -> Math.max(1, form.size() - 1);
                default -> -1;
            };
            if (arity >= 1 && form.size() == arity + 1) {
                for (int i = 1; i < form.size(); i++) validate(form.get(i), names);
                return;
            }
        }
        throw new IllegalArgumentException("Invalid terrain expression: " + value);
    }
}
