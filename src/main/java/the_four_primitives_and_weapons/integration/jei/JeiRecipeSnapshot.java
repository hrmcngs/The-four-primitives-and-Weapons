package the_four_primitives_and_weapons.integration.jei;

import java.util.*;

/** Pure recipe update planning, independent of JEI/Minecraft bootstrapping. */
public final class JeiRecipeSnapshot<T> {
    public record Change<T>(List<T> hide, List<T> add, List<T> show) {}
    private final Map<T, T> known = new HashMap<>();
    private List<T> shown = List.of();
    public List<T> shown() { return shown; }
    public void reset(List<T> initial) {
        known.clear();
        for (T recipe : initial) known.put(recipe, recipe);
        shown = List.copyOf(initial);
    }
    public Change<T> update(List<T> incoming) {
        var previous = shown;
        List<T> added = new ArrayList<>(), next = new ArrayList<>();
        for (T recipe : new LinkedHashSet<>(incoming)) {
            T canonical = known.get(recipe);
            if (canonical == null) { canonical = recipe; known.put(recipe, recipe); added.add(recipe); }
            next.add(canonical);
        }
        shown = List.copyOf(next);
        return new Change<>(previous, List.copyOf(added), shown);
    }
}
