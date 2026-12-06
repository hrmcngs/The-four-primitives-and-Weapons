package the_four_primitives_and_weapons.damage;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** Command-only elemental hit. Metadata must not depend on an optional DamageSource mixin. */
public final class ElementalCommandDamageSource extends ElementalDamageSource {
    public ElementalCommandDamageSource(DamageSource original, ElementType element, int level, Entity commandEntity) {
        super(original, element, level, commandEntity);
        setElementType(element);
        setElementLevel(level);
    }
    public static DamageSource create(Level world, ElementType element, Entity attacker, int level) {
        return new ElementalCommandDamageSource(ModDamageSources.ofElement(world, element, attacker), element, level, attacker);
    }
    /** Used only inside vanilla /damage, never on DoT/chain/skilled damage events. */
    public static DamageSource fromVanillaCommand(DamageSource source, Entity commandEntity) {
        if (source instanceof ElementalCommandDamageSource) return source;
        for (ElementType element : ElementType.values()) {
            if (element != ElementType.NONE && source.is(ModDamageSources.keyFor(element)))
                return new ElementalCommandDamageSource(source, element, 1, commandEntity);
        }
        return source;
    }
    @Override public void setElementType(ElementType element) {
        if (element == null || element == ElementType.NONE) throw new IllegalArgumentException("Command damage requires an element");
        super.setElementType(element);
    }
    @Override public void setElementLevel(int level) {
        if (level < 1 || level > 100) throw new IllegalArgumentException("Command element level must be 1..100");
        super.setElementLevel(level);
    }
}
