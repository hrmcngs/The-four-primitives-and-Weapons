package the_four_primitives_and_weapons.util;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import the_four_primitives_and_weapons.item.IronKatanaItem;
import the_four_primitives_and_weapons.damage.ElementType;
import the_four_primitives_and_weapons.damage.ElementDamageKind;
import the_four_primitives_and_weapons.damage.ElementalDamageUtils;

/** Rolls once on the server; stack NBT keeps the result across saves and transfers. */
public final class IronKatanaRoll {
    private static final String ROLLED = "IronKatanaRolled";
    private static final ElementType[] ELEMENTS = java.util.Arrays.stream(ElementType.values())
            .filter(element -> element != ElementType.NONE).toArray(ElementType[]::new);
    private static final ElementDamageKind[] KINDS = ElementDamageKind.values();
    private static final int[] COLORS = {
            0x242424, 0xE8DFCC, 0x8E3038, 0x28465C, 0x35604B, 0x674675, 0x93653B, 0xB99C62
    };

    private IronKatanaRoll() {}

    public static void initialize(ItemStack stack, RandomSource random) {
        if (!(stack.getItem() instanceof IronKatanaItem)) return;
        var tag = stack.getOrCreateTag();
        if (tag.getBoolean(ROLLED)) return;
        // Explicit command/recipe settings take precedence over generated defaults.
        if (!tag.contains("ElementType"))
            ElementalDamageUtils.setElement(stack, ELEMENTS[random.nextInt(ELEMENTS.length)], 1);
        if (!tag.contains("ElementDamageKind"))
            ElementalDamageUtils.setElementKind(stack, KINDS[random.nextInt(KINDS.length)]);
        if (!tag.contains(KatanaFittings.TSUKA_WRAP_KEY))
            KatanaFittings.setTsukaWrap(stack, KatanaFittings.WRAPS[random.nextInt(KatanaFittings.WRAPS.length)]);
        if (!tag.contains(KatanaFittings.TSUBA_STYLE_KEY))
            KatanaFittings.setTsubaStyle(stack, KatanaFittings.TSUBAS[random.nextInt(KatanaFittings.TSUBAS.length)]);
        for (String key : new String[] {KatanaFittings.TSUKA_KEY, KatanaFittings.TSUKA_BASE_KEY,
                KatanaFittings.TSUBA_KEY, KatanaFittings.KASHIRA_KEY, KatanaFittings.FUCHI_KEY,
                KatanaFittings.HABAKI_KEY}) {
            if (!tag.contains(key)) tag.putInt(key, COLORS[random.nextInt(COLORS.length)]);
        }
        tag.putBoolean(ROLLED, true);
    }
}
