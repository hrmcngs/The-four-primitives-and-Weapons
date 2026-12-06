package the_four_primitives_and_weapons.brewing;

import java.nio.charset.StandardCharsets;
import java.util.*;
import the_four_primitives_and_weapons.ai.lisp.LispInterpreter;

/** Compiles bounded, declarative Lisp reactions once; evaluating a recipe never changes a world. */
public final class CauldronBrewingScript {
    public static final int MAX_BYTES = 16384;
    public record Recipe(String potion, String ingredient, String result, int heat) {
        public Recipe { if (heat < 1 || heat > 2) throw new IllegalArgumentException("Heat must be 1 or 2"); }
    }
    private record Key(String potion, String ingredient) {}
    private final Map<Key, Recipe> recipes;
    private CauldronBrewingScript(Map<Key, Recipe> recipes) { this.recipes = Map.copyOf(recipes); }
    public Collection<Recipe> recipes() { return recipes.values(); }
    public String result(String potion, String ingredient) {
        var recipe = recipes.get(new Key(potion, ingredient));
        return recipe == null ? null : recipe.result();
    }
    public Recipe recipe(String potion, String ingredient) { return recipes.get(new Key(potion, ingredient)); }
    public static CauldronBrewingScript compile(String source) {
        checkStructure(source);
        Object parsed = new LispInterpreter().parse("(seq\n" + source + "\n)");
        var wrapper = form(parsed, "seq");
        if (wrapper.size() != 2) throw new IllegalArgumentException("Expected one cauldron-brewing form");
        var root = form(wrapper.get(1), "cauldron-brewing");
        if (root.size() > 257) throw new IllegalArgumentException("At most 256 cauldron recipes");
        Map<Key, Recipe> recipes = new LinkedHashMap<>();
        for (int i = 1; i < root.size(); i++) {
            var row = form(root.get(i), "recipe");
            if (row.size() != 4 && row.size() != 5) throw new IllegalArgumentException("recipe needs potion, ingredient, result and optional heat");
            int heat = 1;
            if (row.size() == 5) {
                if (!(row.get(4) instanceof Number n) || (n.doubleValue() != 1 && n.doubleValue() != 2))
                    throw new IllegalArgumentException("Heat must be 1 or 2");
                heat = ((Number) row.get(4)).intValue();
            }
            var recipe = new Recipe(id(row.get(1)), id(row.get(2)), id(row.get(3)), heat);
            if (recipes.putIfAbsent(new Key(recipe.potion(), recipe.ingredient()), recipe) != null)
                throw new IllegalArgumentException("Duplicate cauldron reaction: " + recipe);
        }
        return new CauldronBrewingScript(recipes);
    }
    private static String id(Object value) {
        if (!(value instanceof String id) || id.length() > 256 || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
            throw new IllegalArgumentException("Expected a quoted namespaced registry ID");
        return id;
    }
    private static List<?> form(Object value, String name) {
        if (!(value instanceof List<?> list) || list.isEmpty()
                || !(list.get(0) instanceof LispInterpreter.Symbol symbol) || !symbol.name.equals(name))
            throw new IllegalArgumentException("Expected " + name + " form");
        return list;
    }
    private static void checkStructure(String source) {
        if (source.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) throw new IllegalArgumentException("Brewing Lisp exceeds 16 KiB");
        int depth = 0, forms = 0;
        boolean quoted = false, comment = false;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '\n' || c == '\r') comment = false;
            if (comment) continue;
            if (quoted) {
                // Registry IDs never need escapes; rejecting them also avoids parser ambiguity.
                if (c == '\\') throw new IllegalArgumentException("Escapes are not allowed in brewing IDs");
                if (c == '"') quoted = false;
                continue;
            }
            if (c == ';') { comment = true; continue; }
            if (c == '"') { quoted = true; continue; }
            if (c == '(' && (++depth > 8 || ++forms > 258)) throw new IllegalArgumentException("Brewing Lisp too complex");
            if (c == ')' && --depth < 0) throw new IllegalArgumentException("Unexpected closing parenthesis");
        }
        if (quoted || depth != 0) throw new IllegalArgumentException("Unclosed brewing expression");
    }
}
