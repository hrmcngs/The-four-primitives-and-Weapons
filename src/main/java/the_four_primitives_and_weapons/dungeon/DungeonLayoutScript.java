package the_four_primitives_and_weapons.dungeon;

import java.util.*;
import the_four_primitives_and_weapons.ai.lisp.LispInterpreter;

/** Seeded, bounded layout generation. Minecraft placement is deliberately a separate step. */
public final class DungeonLayoutScript {
    public static final int MAX_SOURCE_BYTES = 8192;
    public static final int CELL_SIZE = 16;
    public static final String DEFAULT_SOURCE = """
            (define room-count 12)
            (rule room-width (+ 5 (* 2 (rand-int 0 3))))
            (rule room-depth (+ 5 (* 2 (rand-int 0 3))))
            (rule next-cell (rand-int 0 (- frontier-count 1)))
            (rule room-template (rand-int 0 (- template-count 1)))
            """;
    public record Cell(int x, int z) {}
    public record Shape(int width, int depth) {
        public Shape {
            if (width < 7 || width > 13 || depth < 7 || depth > 13 || width % 2 == 0 || depth % 2 == 0)
                throw new IllegalArgumentException("NBT rooms require odd X/Z sizes from 7 to 13");
        }
    }
    public record Room(Cell cell, int width, int depth, int parent, int templateIndex) {}
    public record Layout(long seed, List<Room> rooms) {
        public Layout { rooms = List.copyOf(rooms); }
    }
    private final int roomCount;
    private final Map<String, Object> rules;

    private DungeonLayoutScript(int roomCount, Map<String, Object> rules) {
        this.roomCount = roomCount;
        this.rules = Map.copyOf(rules);
    }

    public static DungeonLayoutScript compile(String source) {
        checkStructure(source);
        Object ast = new LispInterpreter().parse("(seq\n" + source + "\n)");
        if (!(ast instanceof List<?> forms)) throw new IllegalArgumentException("Expected dungeon forms");
        Integer count = null;
        Map<String, Object> rules = new HashMap<>();
        for (int i = 1; i < forms.size(); i++) {
            if (!(forms.get(i) instanceof List<?> form) || form.size() != 3
                    || !(form.get(0) instanceof LispInterpreter.Symbol operation)
                    || !(form.get(1) instanceof LispInterpreter.Symbol name)) {
                throw new IllegalArgumentException("Expected (define room-count N) or (rule name expression)");
            }
            if (operation.name.equals("define") && name.name.equals("room-count") && count == null) {
                count = integer(form.get(2), 1, 64);
            } else if (operation.name.equals("rule")
                    && Set.of("room-width", "room-depth", "next-cell", "room-template").contains(name.name)
                    && !rules.containsKey(name.name)) {
                validate(form.get(2));
                rules.put(name.name, form.get(2));
            } else throw new IllegalArgumentException("Unknown or duplicate dungeon definition: " + name.name);
        }
        if (count == null || !rules.keySet().containsAll(Set.of("room-width", "room-depth", "next-cell")))
            throw new IllegalArgumentException("Dungeon needs room-count and all three layout rules");
        return new DungeonLayoutScript(count, rules);
    }

    public Layout generate(long seed) {
        return generate(seed, List.of());
    }

    public Layout generate(long seed, List<Shape> templates) {
        templates = List.copyOf(templates);
        if (templates.size() > 32) throw new IllegalArgumentException("At most 32 room templates");
        // RNG and interpreter belong to this generation only: previews do not affect one another.
        Random random = new Random(seed);
        LispInterpreter interpreter = new LispInterpreter();
        interpreter.registerFunction("rand-int", args -> {
            int min = integer(args.get(0), -1_000_000, 1_000_000);
            int max = integer(args.get(1), min, 1_000_000);
            return min + random.nextInt(max - min + 1);
        });
        List<Room> rooms = new ArrayList<>();
        Set<Cell> occupied = new HashSet<>();
        // Stable insertion order is part of reproducibility. Value is the parent room index.
        LinkedHashMap<Cell, Integer> frontier = new LinkedHashMap<>();
        frontier.put(new Cell(0, 0), -1);
        for (int index = 0; index < roomCount; index++) {
            Map<String, Object> sensors = Map.of("room-index", index,
                    "room-count", roomCount, "frontier-count", frontier.size(), "template-count", templates.size());
            int choice = integer(interpreter.eval(rules.get("next-cell"), sensors), 0, frontier.size() - 1);
            var candidate = new ArrayList<>(frontier.entrySet()).get(choice);
            Cell cell = candidate.getKey();
            int template = -1;
            int width, depth;
            if (templates.isEmpty()) {
                width = integer(interpreter.eval(rules.get("room-width"), sensors), 3, 13);
                depth = integer(interpreter.eval(rules.get("room-depth"), sensors), 3, 13);
            } else {
                Object expression = rules.get("room-template");
                template = expression == null ? 0 : integer(interpreter.eval(expression, sensors), 0, templates.size() - 1);
                width = templates.get(template).width();
                depth = templates.get(template).depth();
            }
            rooms.add(new Room(cell, width, depth, candidate.getValue(), template));
            frontier.remove(cell);
            occupied.add(cell);
            for (Cell neighbor : List.of(new Cell(cell.x + 1, cell.z), new Cell(cell.x, cell.z + 1),
                    new Cell(cell.x - 1, cell.z), new Cell(cell.x, cell.z - 1))) {
                if (!occupied.contains(neighbor)) frontier.putIfAbsent(neighbor, index);
            }
        }
        return new Layout(seed, rooms);
    }

    private static int integer(Object value, int min, int max) {
        if (!(value instanceof Number n) || !Double.isFinite(n.doubleValue())
                || n.doubleValue() != Math.rint(n.doubleValue()) || n.doubleValue() < min || n.doubleValue() > max) {
            throw new IllegalArgumentException("Expected integer in [" + min + ", " + max + "]: " + value);
        }
        return ((Number) value).intValue();
    }

    private static void validate(Object expression) {
        if (expression instanceof Number n && Double.isFinite(n.doubleValue())) return;
        if (expression instanceof LispInterpreter.Symbol s
                && Set.of("room-index", "room-count", "frontier-count", "template-count").contains(s.name)) return;
        if (expression instanceof List<?> form && !form.isEmpty()
                && form.get(0) instanceof LispInterpreter.Symbol op) {
            int arity = switch (op.name) {
                case "if" -> 3;
                case "+", "-", "*", "/", "min", "max", "<", ">", "<=", ">=", "=", "rand-int" -> 2;
                default -> -1;
            };
            if (arity >= 0 && form.size() == arity + 1) {
                for (int i = 1; i < form.size(); i++) validate(form.get(i));
                return;
            }
        }
        throw new IllegalArgumentException("Invalid dungeon expression: " + expression);
    }

    private static void checkStructure(String source) {
        if (source.length() > MAX_SOURCE_BYTES) throw new IllegalArgumentException("Dungeon source exceeds limit");
        int depth = 0, forms = 0;
        boolean comment = false;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '\n') comment = false;
            if (comment) continue;
            if (c == ';') { comment = true; continue; }
            if (c == '"') throw new IllegalArgumentException("Dungeon rules do not accept strings");
            if (c == '(' && (++depth > 32 || ++forms > 256)) throw new IllegalArgumentException("Dungeon rules too complex");
            if (c == ')' && --depth < 0) throw new IllegalArgumentException("Unexpected closing parenthesis");
        }
        if (depth != 0) throw new IllegalArgumentException("Unclosed parenthesis");
    }
}
