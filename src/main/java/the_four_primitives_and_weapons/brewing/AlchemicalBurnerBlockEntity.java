package the_four_primitives_and_weapons.brewing;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModBlockEntities;

/** Fuel is spent by reactions; ignition expires using one scheduled block tick. */
public final class AlchemicalBurnerBlockEntity extends BlockEntity {
    public static final int POWDER_CHARGES = 128, ROD_CHARGES = 512, MAX_CHARGES = 4096;
    public static final int FIRE_TICKS = 20 * 60 * 5;
    private int charges;
    private long fireUntil;
    public AlchemicalBurnerBlockEntity(BlockPos pos, BlockState state) {
        super(TheFourPrimitivesAndWeaponsModBlockEntities.ALCHEMICAL_BURNER.get(), pos, state);
    }
    public int charges() { return charges; }
    public boolean burning() { return level != null && charges > 0 && fireUntil > level.getGameTime(); }
    public int remainingFireSeconds() {
        if (!burning()) return 0;
        return (int) ((Math.min(FIRE_TICKS, fireUntil - level.getGameTime()) + 19) / 20);
    }
    public boolean ignite() {
        if (level == null || level.isClientSide || charges <= 0 || burning()) return false;
        fireUntil = level.getGameTime() + FIRE_TICKS;
        setChanged(); refresh(); scheduleExpiry();
        return true;
    }
    public void expire() { refresh(); scheduleExpiry(); }
    private void scheduleExpiry() {
        if (level != null && !level.isClientSide && burning())
            level.scheduleTick(worldPosition, getBlockState().getBlock(), (int) Math.min(FIRE_TICKS, fireUntil - level.getGameTime()));
    }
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
        return spend(1);
    }
    public boolean spend(int amount) {
        if (level == null || level.isClientSide || !burning() || amount < 0 || amount > 512 || charges < amount) return false;
        if (amount == 0) return true;
        charges -= amount;
        if (charges == 0) fireUntil = 0;
        setChanged(); refresh();
        return true;
    }
    private void refresh() {
        if (level == null || level.isClientSide) return;
        var state = level.getBlockState(worldPosition);
        if (state.getBlock() instanceof AlchemicalBurnerBlock && state.getValue(AlchemicalBurnerBlock.LIT) != burning())
            level.setBlock(worldPosition, state.setValue(AlchemicalBurnerBlock.LIT, burning()), 3);
    }
    @Override public void onLoad() { super.onLoad(); refresh(); scheduleExpiry(); }
    @Override protected void saveAdditional(CompoundTag tag) { super.saveAdditional(tag); tag.putInt("Charges", charges); tag.putLong("FireUntil", fireUntil); }
    @Override public void load(CompoundTag tag) {
        super.load(tag); charges = Math.max(0, Math.min(MAX_CHARGES, tag.getInt("Charges")));
        fireUntil = Math.max(0, tag.getLong("FireUntil"));
        refresh(); scheduleExpiry();
    }
}
