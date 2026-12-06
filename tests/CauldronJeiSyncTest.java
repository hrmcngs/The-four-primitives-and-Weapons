import java.util.*;
import the_four_primitives_and_weapons.brewing.CauldronBrewingScript.Recipe;
import the_four_primitives_and_weapons.integration.jei.JeiRecipeSnapshot;

/** Verify recipe replacement and identity preservation without launching JEI or Minecraft. */
public final class CauldronJeiSyncTest {
    private static void check(boolean value, String reason) { if (!value) throw new AssertionError(reason); }
    public static void main(String[] args) {
        var index = new JeiRecipeSnapshot<Recipe>();
        var first = new Recipe("minecraft:awkward", "minecraft:sugar", "minecraft:swiftness", 1);
        var changed = new Recipe("minecraft:awkward", "minecraft:sugar", "minecraft:strong_swiftness", 2);
        check(index.shown().isEmpty(), "No stale recipes before synchronization");
        var initial = index.update(List.of(first));
        check(initial.hide().isEmpty() && initial.add().equals(List.of(first)) && initial.show().equals(List.of(first)), "First snapshot must add the server recipe");
        var repeated = index.update(List.of(new Recipe(first.potion(), first.ingredient(), first.result(), first.heat())));
        check(repeated.add().isEmpty() && repeated.show().get(0) == first, "Identical reload must reuse the actual registered instance");
        var replacement = index.update(List.of(changed));
        check(replacement.hide().get(0) == first && replacement.add().get(0) == changed && replacement.show().get(0) == changed,
                "Changed recipe must hide the old instance and add the new one");
        var returning = index.update(List.of(new Recipe(first.potion(), first.ingredient(), first.result(), first.heat())));
        check(returning.add().isEmpty() && returning.hide().get(0) == changed && returning.show().get(0) == first,
                "Returning recipe must unhide its canonical instance without adding duplicates");
        var duplicate = index.update(List.of(first, first));
        check(duplicate.show().size() == 1 && duplicate.add().isEmpty(), "Duplicate snapshots must not duplicate visible recipes");
        var empty = index.update(List.of());
        check(empty.hide().get(0) == first && empty.show().isEmpty(), "Empty snapshots must remove every old visible recipe");
        index.reset(List.of());
        var anotherServer = index.update(List.of(first));
        check(anotherServer.hide().isEmpty() && anotherServer.add().size() == 1, "A new server/runtime must have no cached recipe identities");
        var seeded = new JeiRecipeSnapshot<Recipe>();
        seeded.reset(List.of(first));
        check(seeded.update(List.of(first)).add().isEmpty(), "Recipes registered before runtime startup must not be registered twice");
        System.out.println("PASS JEI update planning, replacement, duplicate prevention, canonical identity and server/runtime reset");
    }
}
