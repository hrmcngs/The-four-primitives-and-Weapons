package the_four_primitives_and_weapons.brewing;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModBlockEntities;

/** Charges are spent only by successful reactions. No ticker or idle fuel consumption. */
public final class AlchemicalBurnerBlockEntity extends BlockEntity {
    public static final int POWDER_CHARGES = 128, ROD_CHARGES = 512, MAX_CHARGES = 4096;
    private int charges;
    public AlchemicalBurnerBlockEntity(BlockPos pos, BlockState state) {
        super(TheFourPrimitivesAndWeaponsModBlockEntities.ALCHEMICAL_BURNER.get(), pos, state);
    }
    public int charges() { return charges; }
    public static int fuelValue(ItemStack stack) {
        if (stack.is(Items.BLAZE_POWDER)) return POWDER_CHARGES;
        if (stack.is(Items.BLAZE_ROD)) return ROD_CHARGES;
        return 0;
    }
    public boolean fuel(ItemStack stack, boolean consume) {
        int amount = fuelValue(stack);
        if (level == null || level.isClientSide || amount == 0 || charges > MAX_CHARGES - amount) return false;
        charges += amount;
        if (consume) stack.shrink(1);
        setChanged(); refresh();
        return true;
    }
    public boolean spend() {
        if (level == null || level.isClientSide || charges <= 0) return false;
        charges--; setChanged(); refresh();
        return true;
    }
    private void refresh() {
        if (level == null || level.isClientSide) return;
        var state = level.getBlockState(worldPosition);
        if (state.getBlock() instanceof AlchemicalBurnerBlock && state.getValue(AlchemicalBurnerBlock.LIT) != (charges > 0))
            level.setBlock(worldPosition, state.setValue(AlchemicalBurnerBlock.LIT, charges > 0), 3);
    }
    @Override public void onLoad() { super.onLoad(); refresh(); }
    @Override protected void saveAdditional(CompoundTag tag) { super.saveAdditional(tag); tag.putInt("Charges", charges); }
    @Override public void load(CompoundTag tag) {
        super.load(tag); charges = Math.max(0, Math.min(MAX_CHARGES, tag.getInt("Charges"))); refresh();
    }
}
