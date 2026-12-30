package the_four_primitives_and_weapons.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import the_four_primitives_and_weapons.TheFourPrimitivesAndWeaponsMod;
import the_four_primitives_and_weapons.init.BladeDimensionItems;
import the_four_primitives_and_weapons.entity.BoundaryBladeRitualEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 専用の境界剣を剣界の書で導く、剣の原への往還儀式。 */
@Mod.EventBusSubscriber(modid = TheFourPrimitivesAndWeaponsMod.MODID)
public final class BladeDimensionTravelHandler {
    public static final ResourceKey<Level> BLADE_FIELD = ResourceKey.create(Registries.DIMENSION,
            new ResourceLocation(TheFourPrimitivesAndWeaponsMod.MODID, "blade_field"));

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !event.getEntity().isShiftKeyDown()) return;
        ItemStack weapon = event.getEntity().getMainHandItem();
        ItemStack book = event.getEntity().getOffhandItem();
        if (!weapon.is(BladeDimensionItems.BOUNDARY_BLADE.get()) ||
                !book.is(BladeDimensionItems.BLADE_FIELD_TOME.get())) return;

        if (!event.getLevel().isClientSide && event.getEntity() instanceof ServerPlayer player) beginTravelRitual(player);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
    }

    private static void beginTravelRitual(ServerPlayer player) {
        if (player.getCooldowns().isOnCooldown(weaponItem())) return;
        // 既に自分の剣が待っている間は重ねて呼び出さない。
        if (!player.serverLevel().getEntitiesOfClass(BoundaryBladeRitualEntity.class,
                player.getBoundingBox().inflate(64.0D), blade -> blade.isWaitingFor(player)).isEmpty()) return;
        spawnRitual(player, false);
        player.swing(InteractionHand.MAIN_HAND, true);
        player.getCooldowns().addCooldown(weaponItem(), 20);
        player.displayClientMessage(Component.translatable(
                "message.the_four_primitives_and_weapons.boundary_blade.touch"), true);
    }

    /** 現れた剣を召喚者がクリックした時だけ、突き立ての演出に合わせて転移する。 */
    public static void onBladeClicked(ServerPlayer player) {
        ResourceKey<Level> origin = player.level().dimension();
        int delay = BoundaryBladeRitualEntity.TRAVEL - BoundaryBladeRitualEntity.WINDUP;
        player.getCooldowns().addCooldown(weaponItem(), delay + 30);
        TheFourPrimitivesAndWeaponsMod.queueServerWork(delay, () -> {
            // 演出中に別の手段で次元を移った場合は、往復先を取り違えないよう中止する。
            if (player.level().dimension().equals(origin)) finishTravel(player);
        });
    }

    /** 左クリック。攻撃硬直で先にキャンセルされていても、剣への接触として受け取る。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onAttackBlade(AttackEntityEvent event) {
        if (!(event.getTarget() instanceof BoundaryBladeRitualEntity blade)) return;
        if (event.getEntity() instanceof ServerPlayer player) blade.click(player, false);
        event.setCanceled(true);
    }

    /** 正面の少し先で、剣を突き立てる地面を探す。壁の中や崖の空中には置かない。 */
    private static Vec3 ritualGround(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 forward = Vec3.directionFromRotation(0.0F, player.getYRot());
        HitResult wall = player.level().clip(new ClipContext(eye, eye.add(forward.scale(3.0D)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 above = wall.getType() == HitResult.Type.MISS ? eye.add(forward.scale(2.5D))
                : wall.getLocation().subtract(forward.scale(0.5D));
        HitResult floor = player.level().clip(new ClipContext(above, above.subtract(0.0D, 8.0D, 0.0D),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return floor.getType() == HitResult.Type.MISS
                ? new Vec3(above.x, player.getY(), above.z) : floor.getLocation();
    }

    private static void spawnRitual(ServerPlayer player, boolean arrival) {
        Vec3 ground = ritualGround(player);
        BoundaryBladeRitualEntity ritual = new BoundaryBladeRitualEntity(player.level(), arrival);
        ritual.setOwner(player.getUUID());
        ritual.moveTo(ground.x, ground.y, ground.z, player.getYRot(), 0.0F);
        player.level().addFreshEntity(ritual);
    }

    private static void finishTravel(ServerPlayer player) {
        if (player.isRemoved() || !player.isAlive()) return;
        boolean returning = player.level().dimension().equals(BLADE_FIELD);
        ServerLevel target = player.server.getLevel(returning ? Level.OVERWORLD : BLADE_FIELD);
        if (target == null) {
            player.displayClientMessage(Component.literal("§c剣の原へ通じる道が見つからない"), true);
            return;
        }
        BlockPos destination = returning ? target.getSharedSpawnPos() : new BlockPos(0, 80, 0);
        // FULLチャンクまで生成し、地形整形Featureの完了前に高さを読む競合を防ぐ。
        target.getChunk(destination.getX() >> 4, destination.getZ() >> 4);
        int safeY = target.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                destination.getX(), destination.getZ());
        BlockPos top = new BlockPos(destination.getX(), safeY, destination.getZ());
        target.playSound(null, top, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.7F, 1.2F);
        player.teleportTo(target, top.getX() + 0.5D, top.getY() + 0.05D, top.getZ() + 0.5D,
                player.getYRot(), player.getXRot());
        spawnRitual(player, true);
    }

    private static net.minecraft.world.item.Item weaponItem() {
        return BladeDimensionItems.BOUNDARY_BLADE.get();
    }
}
