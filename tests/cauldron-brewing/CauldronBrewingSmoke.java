import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import the_four_primitives_and_weapons.brewing.*;
import the_four_primitives_and_weapons.world.*;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModBlocks;

/** Real Forge events, cauldron contents, item consumption and persistence in a disposable world. */
public final class CauldronBrewingSmoke {
    private static final class Brewer extends FakePlayer {
        final List<String> messages = new ArrayList<>();
        Brewer(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "BrewingSmoke"));
            connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND) {
                @Override public void send(Packet<?> packet) {}
            }, this);
        }
        @Override public void displayClientMessage(Component message, boolean overlay) { messages.add(message.getString()); }
    }
    private static void check(boolean value, String reason) { if (!value) throw new AssertionError(reason); }
    private static ItemStack potion(Potion potion) { return PotionUtils.setPotion(new ItemStack(Items.POTION), potion); }
    private static PlayerInteractEvent.RightClickBlock interact(Brewer player, BlockPos pos, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }
    private static void empty(ServerLevel world, BlockPos pos) {
        world.setBlockAndUpdate(pos, Blocks.CAULDRON.defaultBlockState());
        CauldronPotionData.get(world).remove(pos);
        CauldronBloodData.get(world).remove(pos);
        CauldronColorData.get(world).removeColor(pos);
    }
    public static String run(MinecraftServer server) throws Exception {
        var world = server.overworld();
        var pos = world.getSharedSpawnPos().above(3);
        var player = new Brewer(world);
        player.setPos(Vec3.atCenterOf(pos));
        var data = CauldronPotionData.get(world);
        check("minecraft:swiftness".equals(CauldronBrewingReload.current().result("minecraft:awkward", "minecraft:sugar")), "Bundled Lisp must load");
        empty(world, pos);
        world.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var original = potion(Potions.LONG_STRENGTH);
        original.setHoverName(Component.literal("My potion"));
        original.getOrCreateTag().putString("CustomMetadata", "preserved");
        interact(player, pos, original.copy());
        check(data.has(pos) && PotionUtils.getPotion(data.getPotion(pos)) == Potions.LONG_STRENGTH, "Preserve vanilla identity on pour");
        var saved = CauldronPotionData.load(data.save(new CompoundTag()));
        check(ItemStack.isSameItemSameTags(saved.getPotion(pos), original), "NBT persistence must preserve identity, names and custom tags");
        var defensive = data.getPotion(pos);
        defensive.getOrCreateTag().putString("CustomMetadata", "changed");
        check(data.getPotion(pos).getTag().getString("CustomMetadata").equals("preserved"), "Saved stack must not be externally mutable");
        interact(player, pos, new ItemStack(Items.GLASS_BOTTLE));
        check(ItemStack.isSameItemSameTags(player.getMainHandItem(), original), "A potion alone must come back unchanged without heat");
        check(!data.has(pos) && world.getBlockState(pos).is(Blocks.CAULDRON), "Last bottle empties and clears cauldron");

        for (int i = 0; i < 3; i++) interact(player, pos, potion(Potions.AWKWARD));
        check(world.getBlockState(pos).getValue(LayeredCauldronBlock.LEVEL) == 3, "Three bottles must fit");
        check(PotionUtils.getPotion(data.getPotion(pos)) == Potions.AWKWARD, "Effect-free awkward potion must be stored");
        interact(player, pos, new ItemStack(Items.WATER_BUCKET));
        check(PotionUtils.getPotion(data.getPotion(pos)) == Potions.AWKWARD && player.getMainHandItem().is(Items.WATER_BUCKET),
                "A water bucket must not silently erase the brew");
        var fourth = potion(Potions.AWKWARD);
        interact(player, pos, fourth);
        check(player.getMainHandItem().is(Items.POTION), "Full cauldron must not consume a fourth potion");
        var sugar = new ItemStack(Items.SUGAR, 3);
        interact(player, pos, sugar);
        check(sugar.getCount() == 3 && PotionUtils.getPotion(data.getPotion(pos)) == Potions.AWKWARD, "Unheated brew must not consume or react");
        world.setBlockAndUpdate(pos.below(), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
        check(!CauldronBrewing.heated(world, pos), "Unlit campfire must not heat");
        world.setBlockAndUpdate(pos.below(), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        interact(player, pos, sugar);
        check(sugar.getCount() == 2 && PotionUtils.getPotion(data.getPotion(pos)) == Potions.SWIFTNESS, "Lit campfire and sugar must brew swiftness");
        check(world.getBlockState(pos).getValue(LayeredCauldronBlock.LEVEL) == 3, "A reaction must preserve liquid volume");
        var unrelated = new ItemStack(Items.DIRT, 4);
        interact(player, pos, unrelated);
        check(unrelated.getCount() == 4 && PotionUtils.getPotion(data.getPotion(pos)) == Potions.SWIFTNESS, "Unknown ingredients must remain untouched");
        interact(player, pos, new ItemStack(Items.GLOWSTONE_DUST));
        check(PotionUtils.getPotion(data.getPotion(pos)) == Potions.STRONG_SWIFTNESS, "Existing potion must support further scripted brewing");
        for (int i = 0; i < 3; i++) {
            interact(player, pos, new ItemStack(Items.GLASS_BOTTLE));
            check(ItemStack.isSameItemSameTags(player.getMainHandItem(), potion(Potions.STRONG_SWIFTNESS)), "Every output must be the real vanilla potion");
        }
        check(!data.has(pos) && CauldronColorData.get(world).getColor(pos) == null, "Empty batch must clear persistent color and contents");

        interact(player, pos, potion(Potions.AWKWARD));
        var drop = new ItemEntity(world, pos.getX() + .5, pos.getY() + .6, pos.getZ() + .5, new ItemStack(Items.BLAZE_POWDER, 2));
        world.addFreshEntity(drop);
        CauldronBrewing.tryDroppedIngredients(world, pos);
        check(PotionUtils.getPotion(data.getPotion(pos)) == Potions.STRENGTH && drop.getItem().getCount() == 1, "Dropped ingredients must brew and consume exactly one");
        drop.discard();
        world.setBlockAndUpdate(pos.below(2), Blocks.SOUL_SOIL.defaultBlockState());
        for (var block : List.of(Blocks.FIRE, Blocks.SOUL_FIRE, Blocks.MAGMA_BLOCK, Blocks.LAVA)) {
            world.setBlockAndUpdate(pos.below(), block.defaultBlockState());
            check(CauldronBrewing.heated(world, pos), "Heat source not recognized: " + block);
        }
        var breakEvent = new BlockEvent.BreakEvent(world, pos, world.getBlockState(pos), player);
        CauldronBrewing.broken(breakEvent);
        check(!data.has(pos), "Breaking a brewing cauldron must clear saved contents");

        empty(world, pos);
        world.setBlockAndUpdate(pos, Blocks.WATER_CAULDRON.defaultBlockState());
        check(!interact(player, pos, potion(Potions.WATER)).isCanceled() && !data.has(pos), "Ordinary water must retain vanilla/dye behavior");
        CauldronBloodData.get(world).push(pos, new CompoundTag());
        interact(player, pos, potion(Potions.AWKWARD));
        check(!data.has(pos) && player.getMainHandItem().is(Items.POTION), "Blood must not mix with brewing base");
        CauldronBloodData.get(world).remove(pos);

        // Upgrade the old effects-only save format without losing its effects.
        var legacy = new CompoundTag(); var entries = new ListTag(); var row = new CompoundTag(); var fx = new ListTag();
        row.putLong("p", pos.asLong());
        for (var effect : Potions.STRENGTH.getEffects()) fx.add(effect.save(new CompoundTag()));
        row.put("fx", fx); entries.add(row); legacy.put("entries", entries);
        var migrated = CauldronPotionData.load(legacy);
        check(migrated.has(pos) && PotionUtils.getMobEffects(migrated.getPotion(pos)).size() == 1, "Old effects-only worlds must migrate");
        empty(world, pos);
        interact(player, pos, potion(Potions.HEALING));
        interact(player, pos, potion(Potions.STRENGTH));
        check(PotionUtils.getMobEffects(data.getPotion(pos)).size() == 2, "Existing mixed-effect behavior must remain available");

        empty(world, pos);
        interact(player, pos, potion(Potions.AWKWARD));
        world.setBlockAndUpdate(pos.below(), Blocks.CAMPFIRE.defaultBlockState());
        var rodIngredient = new ItemStack(Items.BLAZE_ROD, 2);
        interact(player, pos, rodIngredient);
        check(rodIngredient.getCount() == 2 && PotionUtils.getPotion(data.getPotion(pos)) == Potions.AWKWARD,
                "A normal campfire must not satisfy a high-heat recipe");
        var burnerPos = pos.below();
        world.setBlockAndUpdate(burnerPos, TheFourPrimitivesAndWeaponsModBlocks.ALCHEMICAL_BURNER.get().defaultBlockState());
        var burner = (AlchemicalBurnerBlockEntity) world.getBlockEntity(burnerPos);
        check(!CauldronBrewing.heated(world, pos), "Empty burner must provide no heat");
        var fuel = new ItemStack(Items.BLAZE_POWDER, 2);
        check(burner.fuel(fuel, true) && fuel.getCount() == 1 && burner.charges() == 128, "Powder must add 128 charges and consume one");
        check(CauldronBrewing.heatLevel(world, pos) == 2 && world.getBlockState(burnerPos).getValue(AlchemicalBurnerBlock.LIT), "Fueled burner provides high heat and light state");
        CauldronBrewing.tryDroppedIngredients(world, pos);
        check(burner.charges() == 128, "Idle burner must not burn fuel");
        interact(player, pos, rodIngredient);
        check(PotionUtils.getPotion(data.getPotion(pos)) == Potions.STRONG_STRENGTH && burner.charges() == 127 && rodIngredient.getCount() == 1,
                "High-heat reaction must consume exactly one charge and ingredient");
        check(!CauldronBrewing.brew(world, pos, new ItemStack(Items.DIRT), true) && burner.charges() == 127, "Failed reaction must not spend fuel");
        var savedBurner = new AlchemicalBurnerBlockEntity(burnerPos, world.getBlockState(burnerPos));
        savedBurner.load(burner.saveWithoutMetadata());
        check(savedBurner.charges() == 127, "Burner charges must survive NBT save/load");
        var drops = Block.getDrops(world.getBlockState(burnerPos), world, burnerPos, burner, player, new ItemStack(Items.IRON_PICKAXE));
        check(drops.size() == 1 && drops.get(0).getTagElement("BlockEntityTag").getInt("Charges") == 127,
                "Breaking must preserve charges on the dropped burner");
        world.setBlockAndUpdate(burnerPos, Blocks.AIR.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, drops.get(0));
        var placement = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, drops.get(0),
                new BlockHitResult(Vec3.atCenterOf(burnerPos.below()), Direction.UP, burnerPos.below(), false));
        check(((BlockItem) drops.get(0).getItem()).place(placement).consumesAction(), "Dropped burner must be placeable");
        burner = (AlchemicalBurnerBlockEntity) world.getBlockEntity(burnerPos);
        check(burner.charges() == 127 && CauldronBrewing.heatLevel(world, pos) == 2, "Replacing burner must restore charges and lit state");
        var almostEmpty = new CompoundTag(); almostEmpty.putInt("Charges", 1); burner.load(almostEmpty);
        empty(world, pos); interact(player, pos, potion(Potions.AWKWARD));
        interact(player, pos, new ItemStack(Items.GOLDEN_APPLE));
        check(PotionUtils.getPotion(data.getPotion(pos)) == Potions.STRONG_REGENERATION && burner.charges() == 0
                && !world.getBlockState(burnerPos).getValue(AlchemicalBurnerBlock.LIT), "Last charge must complete reaction and extinguish burner");
        var overfilled = new CompoundTag(); overfilled.putInt("Charges", Integer.MAX_VALUE); burner.load(overfilled);
        check(burner.charges() == AlchemicalBurnerBlockEntity.MAX_CHARGES && !burner.fuel(fuel, true) && fuel.getCount() == 1, "Fuel cap must prevent waste and clamp invalid saved values");

        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var snapshot = new CauldronBrewingSync.Snapshot(List.copyOf(CauldronBrewingReload.current().recipes()));
            CauldronBrewingSync.Snapshot.write(snapshot, buf);
            check(snapshot.equals(CauldronBrewingSync.Snapshot.read(buf)), "JEI synchronization must preserve exact server recipes and heat requirements");
            buf.clear(); buf.writeVarInt(257);
            boolean rejected = false;
            try { CauldronBrewingSync.Snapshot.read(buf); } catch (IllegalArgumentException expected) { rejected = true; }
            check(rejected, "Oversized JEI recipe snapshots must be rejected");
            CauldronBrewingSync.toPlayer(player);
        } finally { buf.release(); }
        return "PASS loaded Lisp recipes\nPASS unchanged vanilla potion and custom NBT roundtrip\nPASS capacity, heat, consumption and vanilla outputs\nPASS dropped ingredients and heat sources\nPASS cleanup, vanilla water and blood isolation\nPASS legacy save migration and mixed effects\nPASS burner fueling, high heat, fuel accounting and exhaustion\nPASS burner loot and actual re-placement with preserved fuel\nPASS bounded JEI recipe synchronization\nPASS\n";
    }
}
