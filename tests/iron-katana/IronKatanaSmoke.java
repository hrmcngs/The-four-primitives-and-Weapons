import java.util.HashSet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.nbt.CompoundTag;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModItems;
import the_four_primitives_and_weapons.damage.*;
import the_four_primitives_and_weapons.util.*;

public final class IronKatanaSmoke {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    public static String run(MinecraftServer server) {
        var random = RandomSource.create(12345);
        var elements = new HashSet<ElementType>();
        var kinds = new HashSet<ElementDamageKind>();
        var appearances = new HashSet<String>();
        for (int i = 0; i < 256; i++) {
            var stack = new ItemStack(TheFourPrimitivesAndWeaponsModItems.IRON_KATANA.get());
            // Exercise the real inventory entry point, including unselected slots.
            stack.getItem().inventoryTick(stack, server.overworld(), null, 0, false);
            elements.add(ElementalDamageUtils.getElementType(stack));
            kinds.add(ElementalDamageUtils.getElementKind(stack));
            appearances.add(KatanaFittings.getTsukaWrap(stack) + KatanaFittings.getTsubaStyle(stack)
                    + KatanaFittings.tsukaRgb(stack));
            check(ElementalDamageUtils.getElementLevel(stack) == 1, "Starting level is one");
            var saved = stack.save(new CompoundTag());
            var restored = ItemStack.of(saved);
            IronKatanaRoll.initialize(restored, random);
            check(saved.equals(restored.save(new CompoundTag())), "Save/reload must not reroll");
        }
        check(!elements.contains(ElementType.NONE) && elements.size() > 1, "Random nonempty elements");
        check(kinds.size() == 3, "Physical, magic and buildup rolls");
        check(appearances.size() > 100, "Varied fitting appearances");
        var choices = KoshiraeFittings.candidatesFor(
                new ItemStack(TheFourPrimitivesAndWeaponsModItems.IRON_KATANA.get()));
        for (String style : KatanaFittings.WRAPS)
            check(choices.stream().anyMatch(s -> style.equals(KatanaFittings.getTsukaWrap(s))),
                    "Wrap available at fittings table: " + style);
        for (String style : new String[]{"flower", "gear"})
            check(choices.stream().anyMatch(s -> style.equals(KatanaFittings.getTsubaStyle(s))),
                    "New guard available at fittings table: " + style);
        var custom = new ItemStack(TheFourPrimitivesAndWeaponsModItems.IRON_KATANA.get());
        ElementalDamageUtils.setElement(custom, ElementType.FIRE, 7);
        ElementalDamageUtils.setElementKind(custom, ElementDamageKind.MAGIC);
        KatanaFittings.setTsuka(custom, 0x123456);
        IronKatanaRoll.initialize(custom, random);
        check(ElementalDamageUtils.getElementType(custom) == ElementType.FIRE
                && ElementalDamageUtils.getElementLevel(custom) == 7
                && ElementalDamageUtils.getElementKind(custom) == ElementDamageKind.MAGIC
                && KatanaFittings.tsukaRgb(custom) == 0x123456, "Preserve explicit customization");
        var other = new ItemStack(Items.IRON_SWORD);
        var otherBefore = other.save(new CompoundTag());
        IronKatanaRoll.initialize(other, random);
        check(otherBefore.equals(other.save(new CompoundTag())), "Other weapons unchanged");
        return "PASS iron katana: randomized elements/kinds/fittings, persistence, explicit settings\nPASS\n";
    }
}
