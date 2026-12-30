package the_four_primitives_and_weapons.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.network.PlayMessages;
import org.joml.Vector3f;

import java.util.UUID;

import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModCustomEntities;
import the_four_primitives_and_weapons.world.BladeDimensionTravelHandler;

/**
 * 境界剣で剣界へ渡る時の演出専用エンティティ。位置は剣を突き立てる地面。
 * 保存はされない。見た目は BoundaryBladeRitualRenderer が timeline() から計算する。
 *
 * 出発: 白熱した鉄が伸び、叩かれて剣になる → 召喚者のクリック待ち → 突き立て → 門が開いて転移。
 *       クリックされなければ、一定時間で薄れて消える ( 転移しない )。
 * 到着: 空から落ちて突き立ち、しばらくして砕け散る。
 */
public class BoundaryBladeRitualEntity extends Entity {
    /** 剣がクリスタルになって砕け、散りきるまでの長さ ( tick )。 */
    public static final int SHATTER = 18;
    /** 出発演出の区切り ( tick )。 */
    public static final int GATHER = 12, WINDUP = 30, PLUNGE = 35, IMPACT = 39, TRAVEL = 52, DEPART_SHATTER = 54;
    public static final int DEPART_END = DEPART_SHATTER + SHATTER;
    /** クリックされない剣が砕け始める時刻 ( tick )。 */
    public static final int WAIT_END = 230;
    /** 引き伸ばした鉄を叩いて剣の形にする時刻 ( tick )。 */
    public static final int[] STRIKES = {14, 18, 22};
    /** 到着演出の区切り ( tick )。 */
    public static final int ARRIVE_IMPACT = 5, ARRIVE_SHATTER = 40, ARRIVE_END = ARRIVE_SHATTER + SHATTER;
    /** 突き立ってから余韻が鳴るまでの間 ( tick )。 */
    private static final int AFTERSHOCK = 3;
    /** 読み込みが遅いクライアントでも到着演出を見られるよう、サーバー側は長めに残す。 */
    private static final int ARRIVE_LIFETIME = 100;

    private static final DustParticleOptions CYAN =
            new DustParticleOptions(new Vector3f(0.45F, 0.95F, 0.95F), 1.2F);
    private static final EntityDataAccessor<Boolean> DATA_ARRIVAL =
            SynchedEntityData.defineId(BoundaryBladeRitualEntity.class, EntityDataSerializers.BOOLEAN);

    private static final int WAITING = 0, ACTIVATED = 1, FADING = 2;
    private static final EntityDataAccessor<Integer> DATA_STAGE =
            SynchedEntityData.defineId(BoundaryBladeRitualEntity.class, EntityDataSerializers.INT);
    /** 今の段階に入った時の tickCount。サーバーとクライアントがそれぞれの時計で持つ。 */
    private int stageSince;
    /** 召喚者。サーバー側だけで使う。 */
    private UUID owner;
    /** 召喚した右クリックの押しっぱなしを、剣へのクリックとして数えないための記録。 */
    private int lastClick;
    private boolean useReleased;

    public BoundaryBladeRitualEntity(EntityType<? extends BoundaryBladeRitualEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public BoundaryBladeRitualEntity(PlayMessages.SpawnEntity packet, Level level) {
        this(TheFourPrimitivesAndWeaponsModCustomEntities.BOUNDARY_BLADE_RITUAL.get(), level);
    }

    public BoundaryBladeRitualEntity(Level level, boolean arrival) {
        this(TheFourPrimitivesAndWeaponsModCustomEntities.BOUNDARY_BLADE_RITUAL.get(), level);
        this.entityData.set(DATA_ARRIVAL, arrival);
    }

    public boolean isArrival() { return this.entityData.get(DATA_ARRIVAL); }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_ARRIVAL, false);
        this.entityData.define(DATA_STAGE, WAITING);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_STAGE.equals(key)) this.stageSince = this.tickCount;
    }

    public void setOwner(UUID owner) { this.owner = owner; }

    /** まだ転移にも消滅にも進んでいない、この召喚者の剣か。 */
    public boolean isWaitingFor(Player player) {
        return !isRemoved() && !isArrival() && stage() == WAITING && player.getUUID().equals(this.owner);
    }

    private int stage() { return this.entityData.get(DATA_STAGE); }

    /** 演出上の時刻。クリックされるまでは WINDUP の手前で止まる。 */
    public float timeline(float partialTick) {
        if (isArrival()) return this.tickCount + partialTick;
        if (stage() == ACTIVATED) return WINDUP + (this.tickCount - this.stageSince) + partialTick;
        return Math.min(this.tickCount + partialTick, WINDUP);
    }

    /** 剣が砕けてからの時間 ( tick )。まだ砕けていなければ負。 */
    public float shatterAge(float partialTick) {
        if (isArrival()) return timeline(partialTick) - ARRIVE_SHATTER;
        if (stage() == ACTIVATED) return timeline(partialTick) - DEPART_SHATTER;
        return stage() == FADING ? this.tickCount - this.stageSince + partialTick : -1.0F;
    }

    /** 召喚者が剣をクリックした。剣が現れきった後の、新しいクリックだけを受け付ける。 */
    public void click(ServerPlayer player, boolean useKey) {
        boolean held = useKey && !this.useReleased;
        if (useKey) this.lastClick = this.tickCount;
        if (held || this.tickCount < WINDUP || !isWaitingFor(player)) return;
        this.entityData.set(DATA_STAGE, ACTIVATED);
        BladeDimensionTravelHandler.onBladeClicked(player);
    }

    @Override
    public boolean isPickable() { return !isRemoved() && !isArrival() && stage() != FADING; }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!isPickable()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer) click(serverPlayer, true);
        return InteractionResult.sidedSuccess(this.level().isClientSide);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) clientEffects();
        else serverLifetime();
    }

    private void serverLifetime() {
        // 押しっぱなしの右クリックは4tickごとに届く。間が空けば一度離したとみなす。
        if (this.tickCount - this.lastClick > 6) this.useReleased = true;
        if (isArrival()) {
            if (this.tickCount >= ARRIVE_LIFETIME) this.discard();
        } else if (stage() == ACTIVATED) {
            if (timeline(0.0F) >= DEPART_END) this.discard();
        } else if (stage() == FADING) {
            if (this.tickCount - this.stageSince >= SHATTER) this.discard();
        } else if (this.tickCount >= WAIT_END) {
            this.entityData.set(DATA_STAGE, FADING);
        }
    }

    /** 音と粒子も描画と同じ時計で鳴らし、ずれを防ぐ。 */
    private void clientEffects() {
        int t = (int) timeline(0.0F);
        int shatter = (int) shatterAge(0.0F);
        // FADING は同期を受けた次の tick ( =1 ) から始まるため、他の経路も 1 に揃える。
        if (shatter == 1) {
            sound(SoundEvents.GLASS_BREAK, 1.3F, 1.3F);
            sound(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.8F, 1.6F);
        }
        if (isArrival()) {
            if (t == ARRIVE_IMPACT) impact();
            if (t == ARRIVE_IMPACT + AFTERSHOCK) aftershock();
            return;
        }
        if (stage() == FADING) return;
        if (stage() == WAITING && t >= WINDUP) {
            // クリック待ち。静かに漂わせ、触れられることを時々の音で知らせる。
            if (this.tickCount % 4 == 0) motes(1, 1.2D, 0.04D);
            if (this.tickCount % 40 == 0) sound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7F, 1.2F);
            return;
        }
        if (t == 1) sound(SoundEvents.BEACON_ACTIVATE, 0.7F, 1.7F);
        if (t < GATHER) motes(3, 0.9D, 0.05D);
        // 熱い鉄が伸びる音、叩く音、冷える音。
        if (t == 4) sound(SoundEvents.HONEY_BLOCK_SLIDE, 1.0F, 0.7F);
        if (t == 27) sound(SoundEvents.LAVA_EXTINGUISH, 0.35F, 1.4F);
        for (int i = 0; i < STRIKES.length; i++)
            if (t == STRIKES[i]) hammer(i);
        if (t >= GATHER && t < PLUNGE) motes(2, 1.3D, 0.06D);
        if (t == PLUNGE) sound(SoundEvents.TRIDENT_RIPTIDE_1, 0.8F, 1.4F);
        if (t == IMPACT) impact();
        if (t == IMPACT + AFTERSHOCK) {
            aftershock();
            sound(SoundEvents.PORTAL_TRIGGER, 0.4F, 1.5F);
        }
        if (t > IMPACT && t < DEPART_SHATTER) motes(4, 0.9D, 0.3D);
    }

    /** 槌の一打。根元から切先へ順に火花を散らし、音も少しずつ高くする。 */
    private void hammer(int strike) {
        sound(SoundEvents.ANVIL_PLACE, 0.45F, 1.45F + strike * 0.18F);
        double y = getY() + 1.7D - strike * 0.45D;
        for (int i = 0; i < 12; i++)
            this.level().addParticle(ParticleTypes.ELECTRIC_SPARK, getX(), y, getZ(),
                    (this.random.nextDouble() - 0.5D) * 1.6D, this.random.nextDouble() * 0.9D,
                    (this.random.nextDouble() - 0.5D) * 1.6D);
    }

    private void impact() {
        // 音量は1で頭打ちになるため、低い衝撃・刃の食い込み・金属の響き・足場の砕ける音を重ねて重さを出す。
        sound(SoundEvents.GENERIC_EXPLODE, 0.8F, 0.6F);
        sound(SoundEvents.WARDEN_ATTACK_IMPACT, 1.0F, 0.7F);
        sound(SoundEvents.TRIDENT_HIT_GROUND, 1.0F, 0.6F);
        sound(SoundEvents.ANVIL_LAND, 0.6F, 0.75F);
        sound(this.level().getBlockState(blockPosition().below()).getSoundType().getBreakSound(), 1.0F, 0.6F);
        for (int i = 0; i < 40; i++) {
            double angle = Math.PI * 2.0D * i / 40.0D;
            double speed = 0.12D + this.random.nextDouble() * 0.12D;
            this.level().addParticle(i % 2 == 0 ? ParticleTypes.END_ROD : ParticleTypes.CLOUD,
                    getX(), getY() + 0.15D, getZ(),
                    Math.cos(angle) * speed, 0.03D + this.random.nextDouble() * 0.08D, Math.sin(angle) * speed);
        }
    }

    /** 突き立った直後の余韻。刀身の震えと、遠くへ抜ける地鳴り。 */
    private void aftershock() {
        sound(SoundEvents.BELL_RESONATE, 0.6F, 1.3F);
        sound(SoundEvents.TRIDENT_THUNDER, 0.5F, 0.7F);
    }

    private void motes(int count, double radius, double rise) {
        for (int i = 0; i < count; i++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0D;
            double r = radius * Math.sqrt(this.random.nextDouble());
            double x = getX() + Math.cos(angle) * r, z = getZ() + Math.sin(angle) * r;
            double y = getY() + this.random.nextDouble() * 2.5D;
            if (i % 2 == 0) this.level().addParticle(ParticleTypes.END_ROD, x, y, z, 0.0D, rise, 0.0D);
            else this.level().addParticle(CYAN, x, y, z, 0.0D, 0.0D, 0.0D);
        }
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        this.level().playLocalSound(getX(), getY(), getZ(), sound, SoundSource.PLAYERS, volume, pitch, false);
    }

    /** 光柱と上空から落ちる剣が、足元だけ画面外でも消えないようにする。 */
    @Override
    public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(4.0D, 0.0D, 4.0D).expandTowards(0.0D, 16.0D, 0.0D); }

    @Override
    public boolean isNoGravity() { return true; }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) { }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) { }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
