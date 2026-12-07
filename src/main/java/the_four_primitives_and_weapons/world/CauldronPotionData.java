package the_four_primitives_and_weapons.world;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

/** Per-dimension contents of vanilla cauldrons, including potion identity and custom NBT. */
public class CauldronPotionData extends SavedData {
    private static final String NAME = "tfp_cauldron_potions";
    private final Map<Long, ItemStack> potions = new HashMap<>();
    private final Map<Long, ItemStack> ingredients = new HashMap<>();
    public ItemStack getIngredient(BlockPos pos) { return ingredients.getOrDefault(pos.asLong(), ItemStack.EMPTY).copy(); }
    public Set<Long> ingredientPositions() { return Set.copyOf(ingredients.keySet()); }
    public void setIngredient(BlockPos pos, ItemStack ingredient) {
        if (!has(pos)) return;
        if (ingredient.isEmpty()) ingredients.remove(pos.asLong());
        else ingredients.put(pos.asLong(), new ItemStack(ingredient.getItem()));
        setDirty();
    }
    public static CauldronPotionData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(CauldronPotionData::load, CauldronPotionData::new, NAME);
    }
    public ItemStack getPotion(BlockPos pos) {
        ItemStack stored = potions.get(pos.asLong());
        return stored == null ? ItemStack.EMPTY : stored.copy();
    }
    public List<MobEffectInstance> getEffects(BlockPos pos) {
        ItemStack stored = potions.get(pos.asLong());
        return stored == null ? null : PotionUtils.getMobEffects(stored);
    }
    public boolean has(BlockPos pos) { return potions.containsKey(pos.asLong()); }
    public Set<Long> positions() { return new HashSet<>(potions.keySet()); }
    public void setPotion(BlockPos pos, ItemStack potion) {
        if (!potion.is(Items.POTION)) throw new IllegalArgumentException("Expected a drinkable potion");
        var copy = potion.copy(); copy.setCount(1);
        potions.put(pos.asLong(), copy); setDirty();
        ingredients.remove(pos.asLong());
    }
    public void setEffects(BlockPos pos, List<MobEffectInstance> effects) {
        var potion = new ItemStack(Items.POTION);
        PotionUtils.setCustomEffects(potion, effects.stream().map(MobEffectInstance::new).toList());
        setPotion(pos, potion);
    }
    public void remove(BlockPos pos) {
        boolean changed = potions.remove(pos.asLong()) != null;
        changed |= ingredients.remove(pos.asLong()) != null;
        if (changed) setDirty();
    }
    @Override public CompoundTag save(CompoundTag tag) {
        ListTag entries = new ListTag();
        for (var entry : potions.entrySet()) {
            CompoundTag data = new CompoundTag();
            data.putLong("p", entry.getKey());
            data.put("potion", entry.getValue().save(new CompoundTag()));
            var ingredient = ingredients.get(entry.getKey());
            if (ingredient != null) data.put("ingredient", ingredient.save(new CompoundTag()));
            entries.add(data);
        }
        tag.put("entries", entries);
        return tag;
    }
    public static CauldronPotionData load(CompoundTag tag) {
        var data = new CauldronPotionData();
        ListTag entries = tag.getList("entries", Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.getCompound(i);
            ItemStack potion;
            if (entry.contains("potion", Tag.TAG_COMPOUND)) {
                potion = ItemStack.of(entry.getCompound("potion"));
                if (!potion.is(Items.POTION)) continue;
            } else {
                // Older worlds saved only effects. Preserve those; their original potion ID is unknowable.
                List<MobEffectInstance> effects = new ArrayList<>();
                var fx = entry.getList("fx", Tag.TAG_COMPOUND);
                for (int j = 0; j < fx.size(); j++) {
                    var effect = MobEffectInstance.load(fx.getCompound(j));
                    if (effect != null) effects.add(effect);
                }
                if (effects.isEmpty()) continue;
                potion = PotionUtils.setCustomEffects(new ItemStack(Items.POTION), effects);
            }
            potion.setCount(1);
            data.potions.put(entry.getLong("p"), potion);
            if (entry.contains("ingredient", Tag.TAG_COMPOUND)) {
                var ingredient = ItemStack.of(entry.getCompound("ingredient"));
                if (!ingredient.isEmpty()) data.ingredients.put(entry.getLong("p"), new ItemStack(ingredient.getItem()));
            }
        }
        return data;
    }
}
