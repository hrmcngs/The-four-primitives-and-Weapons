package the_four_primitives_and_weapons.init;

import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.fml.common.Mod;

import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EntityType;

import the_four_primitives_and_weapons.entity.TornadoEntity;
import the_four_primitives_and_weapons.entity.DarkProjectileEntity;
import the_four_primitives_and_weapons.entity.GiantBoneArmEntity;
import the_four_primitives_and_weapons.entity.SeedProjectileEntity;
import the_four_primitives_and_weapons.entity.StabbedWeaponEntity;
import the_four_primitives_and_weapons.TheFourPrimitivesAndWeaponsMod;

/**
 * カスタムエンティティの登録用クラス
 * MCreatorによって自動生成されるファイルとは別に管理
 */
@Mod.EventBusSubscriber(bus = Mod.EventBusSubscriber.Bus.MOD)
public class TheFourPrimitivesAndWeaponsModCustomEntities {
    public static final DeferredRegister<EntityType<?>> REGISTRY = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, TheFourPrimitivesAndWeaponsMod.MODID);

    public static final RegistryObject<EntityType<TornadoEntity>> TORNADO = REGISTRY.register("tornado",
            () -> EntityType.Builder.<TornadoEntity>of(TornadoEntity::new, MobCategory.MISC)
                    .setShouldReceiveVelocityUpdates(true)
                    .setTrackingRange(128)
                    .setUpdateInterval(1)
                    .setCustomClientFactory((spawnEntity, level) -> new TornadoEntity(spawnEntity, level))
                    .sized(1.0f, 1.0f)
                    .build("tornado"));

    public static final RegistryObject<EntityType<DarkProjectileEntity>> DARK_PROJECTILE = REGISTRY.register("dark_projectile",
            () -> EntityType.Builder.<DarkProjectileEntity>of(DarkProjectileEntity::new, MobCategory.MISC)
                    .setShouldReceiveVelocityUpdates(true)
                    .setTrackingRange(64)
                    .setUpdateInterval(1)
                    .setCustomClientFactory((spawnEntity, level) -> new DarkProjectileEntity(spawnEntity, level))
                    .sized(0.5f, 0.5f)
                    .build("dark_projectile"));

    /** 上腕骨刀の特殊技「巨骨の腕」。プレイヤーにアンカーする召喚エンティティ。 */
    public static final RegistryObject<EntityType<GiantBoneArmEntity>> GIANT_BONE_ARM = REGISTRY.register("giant_bone_arm",
            () -> EntityType.Builder.<GiantBoneArmEntity>of(GiantBoneArmEntity::new, MobCategory.MISC)
                    .setShouldReceiveVelocityUpdates(true)
                    .setTrackingRange(128)
                    .setUpdateInterval(1)
                    .fireImmune()
                    .setCustomClientFactory((spawnEntity, level) -> new GiantBoneArmEntity(spawnEntity, level))
                    .sized(1.0f, 1.0f)
                    .build("giant_bone_arm"));

    /** 種の飛び道具 ( 種を耕地/コンポスター以外/空中に右クリックで発射 )。 */
    public static final RegistryObject<EntityType<SeedProjectileEntity>> SEED_PROJECTILE = REGISTRY.register("seed_projectile",
            () -> EntityType.Builder.<SeedProjectileEntity>of(SeedProjectileEntity::new, MobCategory.MISC)
                    .setShouldReceiveVelocityUpdates(true)
                    .setTrackingRange(64)
                    .setUpdateInterval(1)
                    .setCustomClientFactory((spawnEntity, level) -> new SeedProjectileEntity(spawnEntity, level))
                    .sized(0.25f, 0.25f)
                    .build("seed_projectile"));

    public static final RegistryObject<EntityType<the_four_primitives_and_weapons.entity.NinjatoTetherSegmentEntity>> NINJATO_TETHER_SEGMENT =
        REGISTRY.register("ninjato_tether_segment", () -> EntityType.Builder
            .<the_four_primitives_and_weapons.entity.NinjatoTetherSegmentEntity>of(
                the_four_primitives_and_weapons.entity.NinjatoTetherSegmentEntity::new, MobCategory.MISC)
            .sized(0.4F, 0.4F).setTrackingRange(32).setUpdateInterval(1)
            .noSave().noSummon().fireImmune().build("ninjato_tether_segment"));

    /** 境界剣で剣界へ渡る時の演出。 */
    public static final RegistryObject<EntityType<the_four_primitives_and_weapons.entity.BoundaryBladeRitualEntity>> BOUNDARY_BLADE_RITUAL =
        REGISTRY.register("boundary_blade_ritual", () -> EntityType.Builder
            .<the_four_primitives_and_weapons.entity.BoundaryBladeRitualEntity>of(
                the_four_primitives_and_weapons.entity.BoundaryBladeRitualEntity::new, MobCategory.MISC)
            .sized(1.0F, 2.6F).setTrackingRange(64).setUpdateInterval(20).setShouldReceiveVelocityUpdates(false)
            .setCustomClientFactory((spawnEntity, level) ->
                new the_four_primitives_and_weapons.entity.BoundaryBladeRitualEntity(spawnEntity, level))
            .noSave().noSummon().fireImmune().build("boundary_blade_ritual"));

    /** 地面に突き刺さった武器 ( 戦場の建築用 )。 */
    public static final RegistryObject<EntityType<StabbedWeaponEntity>> STABBED_WEAPON = REGISTRY.register("stabbed_weapon",
            () -> EntityType.Builder.<StabbedWeaponEntity>of(StabbedWeaponEntity::new, MobCategory.MISC)
                    .setShouldReceiveVelocityUpdates(false)
                    .setTrackingRange(64)
                    .setUpdateInterval(20)
                    .fireImmune()
                    .setCustomClientFactory((spawnEntity, level) -> new StabbedWeaponEntity(spawnEntity, level))
                    .sized(1.5f, 2.0f) // 表示した武器全体を覆う当たり判定 ( クリックで掴み/編集しやすく )
                    .build("stabbed_weapon"));
}
