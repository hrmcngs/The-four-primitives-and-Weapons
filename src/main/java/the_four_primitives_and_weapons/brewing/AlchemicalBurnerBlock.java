package the_four_primitives_and_weapons.brewing;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

public final class AlchemicalBurnerBlock extends BaseEntityBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 7, 16);
    public AlchemicalBurnerBlock() {
        super(Properties.of().strength(3.5f).requiresCorrectToolForDrops().sound(SoundType.METAL)
                .noOcclusion().lightLevel(state -> state.getValue(LIT) ? 15 : 0));
        registerDefaultState(stateDefinition.any().setValue(LIT, false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(LIT); }
    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new AlchemicalBurnerBlockEntity(pos, state); }
    @Override public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!level.isClientSide && state.getValue(LIT) && entity instanceof LivingEntity living
                && !EnchantmentHelper.hasFrostWalker(living)
                && level.getBlockEntity(pos) instanceof AlchemicalBurnerBlockEntity burner && burner.burning())
            living.hurt(level.damageSources().inFire(), 2.0f);
        super.entityInside(state, level, pos, entity);
    }
    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof AlchemicalBurnerBlockEntity burner)) return InteractionResult.PASS;
        if (!level.isClientSide) {
            var held = player.getItemInHand(hand);
            if (held.is(Items.FLINT_AND_STEEL)) {
                if (burner.ignite()) {
                    if (!player.getAbilities().instabuild) held.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(hand));
                    level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1, 1);
                    player.displayClientMessage(Component.translatable("burner.maw.ignited"), true);
                } else player.displayClientMessage(Component.translatable(burner.charges() == 0 ? "burner.maw.no_fuel" : "burner.maw.already_lit"), true);
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            boolean noRoom = AlchemicalBurnerBlockEntity.fuelValue(held) > 0 && !burner.fuel(held, !player.getAbilities().instabuild);
            int seconds = burner.remainingFireSeconds();
            var status = burner.burning()
                    ? Component.translatable("burner.maw.status_lit", seconds / 60, seconds % 60, burner.charges())
                    : Component.translatable("burner.maw.status_unlit", burner.charges());
            player.displayClientMessage(noRoom ? Component.translatable("burner.maw.full_short").append(status) : status, true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof AlchemicalBurnerBlockEntity burner) burner.expire();
    }
    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT)) level.addParticle(ParticleTypes.END_ROD,
                pos.getX() + .35 + random.nextDouble() * .3, pos.getY() + .5, pos.getZ() + .35 + random.nextDouble() * .3, 0, .01, 0);
    }
    @Override public void appendHoverText(ItemStack stack, BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("burner.maw.tooltip"));
        var tag = stack.getTagElement("BlockEntityTag");
        if (tag != null) tooltip.add(Component.translatable("burner.maw.charges", Math.max(0, Math.min(AlchemicalBurnerBlockEntity.MAX_CHARGES, tag.getInt("Charges"))), AlchemicalBurnerBlockEntity.MAX_CHARGES));
    }
}
