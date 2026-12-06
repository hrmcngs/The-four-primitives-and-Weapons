package the_four_primitives_and_weapons.damage;

import java.util.Objects;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

/** Typed, already-calculated elemental damage; no optional mixin or shared source mutation. */
public class ElementalDamageSource extends DamageSource implements IElementalDamageSource {
    private ElementType element;
    private int level;

    public ElementalDamageSource(DamageSource original, ElementType element, int level, Entity fallbackAttacker) {
        super(original.typeHolder(), original.getDirectEntity(),
                original.getEntity() != null ? original.getEntity() : fallbackAttacker, original.getSourcePosition());
        this.element = Objects.requireNonNull(element);
        if (level < 0) throw new IllegalArgumentException("Element level cannot be negative");
        this.level = level;
    }
    @Override public ElementType getElementType() { return element; }
    @Override public int getElementLevel() { return level; }
    @Override public void setElementType(ElementType element) { this.element = Objects.requireNonNull(element); }
    @Override public void setElementLevel(int level) {
        if (level < 0) throw new IllegalArgumentException("Element level cannot be negative");
        this.level = level;
    }
}
