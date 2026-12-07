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
        int packets;
        Brewer(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "BrewingSmoke"));
            connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND) {
                @Override public void send(Packet<?> packet) { packets++; }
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
        // Compare every normal-potion reaction against Minecraft's own brewing implementation.
        var script = CauldronBrewingReload.current();
        int vanillaReactions = 0;
        for (var input : net.minecraft.core.registries.BuiltInRegistries.POTION) {
            if (input == Potions.EMPTY) continue;
            for (var ingredient : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
                var output = net.minecraft.world.item.alchemy.PotionBrewing.mix(new ItemStack(ingredient), potion(input));
                var result = PotionUtils.getPotion(output);
                var inputId = net.minecraft.core.registries.BuiltInRegistries.POTION.getKey(input).toString();
                var ingredientId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(ingredient).toString();
                var scripted = script.result(inputId, ingredientId);
                if (result != input && output.is(Items.POTION)) {
                    vanillaReactions++;
                    check(net.minecraft.core.registries.BuiltInRegistries.POTION.getKey(result).toString().equals(scripted),
                            "Missing vanilla reaction: " + inputId + " + " + ingredientId);
                } else check(scripted == null, "Unexpected non-vanilla reaction: " + inputId + " + " + ingredientId);
            }
        }
        check(vanillaReactions == script.recipes().size(), "Every generated recipe must match vanilla");
        net.minecraftforge.common.brewing.BrewingRecipeRegistry.addRecipe(new net.minecraftforge.common.brewing.IBrewingRecipe() {
            @Override public boolean isInput(ItemStack stack) {
                return stack.is(Items.POTION) && PotionUtils.getPotion(stack) == Potions.AWKWARD;
            }
            @Override public boolean isIngredient(ItemStack stack) { return stack.is(Items.APPLE) || stack.is(Items.POTATO); }
            @Override public ItemStack getOutput(ItemStack input, ItemStack ingredient) {
                if (!isInput(input) || !isIngredient(ingredient)) return ItemStack.EMPTY;
                var output = potion(Potions.LUCK);
                if (ingredient.is(Items.POTATO)) output.setHoverName(Component.literal("Custom NBT output"));
                return output;
            }
        });
        String brewingProgram;
        try (var stream = server.getResourceManager().getResourceOrThrow(new net.minecraft.resources.ResourceLocation(
                "the_four_primitives_and_weapons", "brewing/cauldron.lisp")).open()) {
            brewingProgram = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        var importedScript = the_four_primitives_and_weapons.brewing.CauldronBrewingScript.compile(
                brewingProgram,
                new the_four_primitives_and_weapons.brewing.CauldronBrewingRecipes());
        check("minecraft:luck".equals(importedScript.result("minecraft:awkward", "minecraft:apple")),
                "Forge-added brewing reactions must be imported without a Lisp recipe entry");
        check(importedScript.result("minecraft:awkward", "minecraft:potato") == null,
                "Custom output NBT must not be silently lost during import");
        check(importedScript.result("minecraft:water", "minecraft:gunpowder") == null,
                "Splash conversion must not become an ordinary drinkable potion recipe");
        empty(world, pos);
        world.setBlockAndUpdate(pos.below(), Blocks.CAMPFIRE.defaultBlockState());
        world.setBlockAndUpdate(pos, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 1));
        var wart = new ItemStack(Items.NETHER_WART, 2);
        interact(player, pos, wart);
        check(wart.getCount() == 1 && PotionUtils.getPotion(data.getPotion(pos)) == Potions.AWKWARD,
                "One level of ordinary water must brew awkward potion");
        interact(player, pos, new ItemStack(Items.SUGAR));
        check(PotionUtils.getPotion(data.getPotion(pos)) == Potions.SWIFTNESS
                && world.getBlockState(pos).getValue(LayeredCauldronBlock.LEVEL) == 1,
                "Single-bottle batch must brew without requiring a full cauldron");
        interact(player, pos, new ItemStack(Items.GLASS_BOTTLE));
        check(PotionUtils.getPotion(player.getMainHandItem()) == Potions.SWIFTNESS && world.getBlockState(pos).is(Blocks.CAULDRON),
                "Single-bottle batch must yield exactly one potion");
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
        check(data.getIngredient(pos).is(Items.SUGAR) && data.getIngredient(pos).getCount() == 1, "Brewed ingredient must be recorded for display");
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
        check(data.getIngredient(pos).isEmpty(), "Empty batch must clear its displayed ingredient");

        interact(player, pos, potion(Potions.AWKWARD));
        var drop = new ItemEntity(world, pos.getX() + .5, pos.getY() + .6, pos.getZ() + .5, new ItemStack(Items.BLAZE_POWDER, 2));
        world.addFreshEntity(drop);
        CauldronBrewing.tryDroppedIngredients(world, pos);
        check(PotionUtils.getPotion(data.getPotion(pos)) == Potions.STRENGTH && drop.getItem().getCount() == 1, "Dropped ingredients must brew and consume exactly one");
        check(data.getIngredient(pos).is(Items.BLAZE_POWDER), "Dropped ingredient must appear in the cauldron display");
        check(CauldronPotionData.load(data.save(new CompoundTag())).getIngredient(pos).is(Items.BLAZE_POWDER), "Displayed ingredient must survive save/load");
        int previousPackets = player.packets;
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.level.ChunkWatchEvent.Watch(player, world.getChunkAt(pos), world));
        check(player.packets == previousPackets + 1, "Watching a chunk must synchronize its ingredient displays");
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
        world.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var rodIngredient = new ItemStack(Items.BLAZE_POWDER, 2);
        interact(player, pos, rodIngredient);
        check(rodIngredient.getCount() == 2 && PotionUtils.getPotion(data.getPotion(pos)) == Potions.AWKWARD,
                "A normal campfire must not satisfy a high-heat recipe");
        var burnerPos = pos.below();
        world.setBlockAndUpdate(burnerPos, TheFourPrimitivesAndWeaponsModBlocks.ALCHEMICAL_BURNER.get().defaultBlockState());
        var burner = (AlchemicalBurnerBlockEntity) world.getBlockEntity(burnerPos);
        check(!CauldronBrewing.heated(world, pos), "Empty burner must provide no heat");
        var lighter = new ItemStack(Items.FLINT_AND_STEEL);
        player.setItemInHand(InteractionHand.MAIN_HAND, lighter);
        var burnerHit = new BlockHitResult(Vec3.atCenterOf(burnerPos), Direction.UP, burnerPos, false);
        world.getBlockState(burnerPos).use(world, player, InteractionHand.MAIN_HAND, burnerHit);
        check(!burner.burning() && lighter.getDamageValue() == 0, "An empty burner must not ignite or damage flint and steel");
        var fuel = new ItemStack(Items.BLAZE_POWDER, 2);
        check(burner.fuel(fuel, true) && fuel.getCount() == 1 && burner.charges() == 128, "Powder must add 128 charges and consume one");
        check(!CauldronBrewing.heated(world, pos), "Fuel alone must not ignite the burner");
        world.getBlockState(burnerPos).use(world, player, InteractionHand.MAIN_HAND, burnerHit);
        check(lighter.getDamageValue() == 1 && burner.burning(), "Flint and steel must ignite and use one durability");
        var exposed = net.minecraft.world.entity.EntityType.COW.create(world);
        float health = exposed.getHealth();
        world.getBlockState(burnerPos).entityInside(world, burnerPos, exposed);
        check(exposed.getHealth() == health - 2, "Contact with the lit burner must deal two fire damage");
        var resistant = net.minecraft.world.entity.EntityType.COW.create(world);
        resistant.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, 200));
        world.getBlockState(burnerPos).entityInside(world, burnerPos, resistant);
        check(resistant.getHealth() == resistant.getMaxHealth(), "Fire resistance must prevent contact damage");
        var protectedMob = net.minecraft.world.entity.EntityType.COW.create(world);
        var boots = new ItemStack(Items.DIAMOND_BOOTS);
        boots.enchant(net.minecraft.world.item.enchantment.Enchantments.FROST_WALKER, 1);
        protectedMob.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, boots);
        world.getBlockState(burnerPos).entityInside(world, burnerPos, protectedMob);
        check(protectedMob.getHealth() == protectedMob.getMaxHealth(), "Frost Walker must protect as it does on vanilla campfires");
        long firstDeadline = burner.saveWithoutMetadata().getLong("FireUntil");
        world.getBlockState(burnerPos).use(world, player, InteractionHand.MAIN_HAND, burnerHit);
        check(lighter.getDamageValue() == 1 && firstDeadline == burner.saveWithoutMetadata().getLong("FireUntil"), "Already-lit clicks must not reset the timer or damage the tool");
        check(CauldronBrewing.heatLevel(world, pos) == 2 && world.getBlockState(burnerPos).getValue(AlchemicalBurnerBlock.LIT), "Fueled burner provides high heat and light state");
        CauldronBrewing.tryDroppedIngredients(world, pos);
        check(burner.charges() == 128, "Idle burner must not burn fuel");
        interact(player, pos, rodIngredient);
        check(PotionUtils.getPotion(data.getPotion(pos)) == Potions.STRENGTH && burner.charges() == 127 && rodIngredient.getCount() == 1,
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
        check(burner.charges() == 127 && CauldronBrewing.heatLevel(world, pos) == 0, "Replacing burner must preserve fuel but require fresh ignition");
        var almostEmpty = new CompoundTag(); almostEmpty.putInt("Charges", 1); burner.load(almostEmpty);
        check(burner.ignite(), "Replaced burner can be relit");
        empty(world, pos); interact(player, pos, potion(Potions.AWKWARD));
        interact(player, pos, new ItemStack(Items.GHAST_TEAR));
        check(PotionUtils.getPotion(data.getPotion(pos)) == Potions.REGENERATION && burner.charges() == 0
                && !world.getBlockState(burnerPos).getValue(AlchemicalBurnerBlock.LIT), "Last charge must complete reaction and extinguish burner");
        var overfilled = new CompoundTag(); overfilled.putInt("Charges", Integer.MAX_VALUE); burner.load(overfilled);
        check(burner.charges() == AlchemicalBurnerBlockEntity.MAX_CHARGES && !burner.fuel(fuel, true) && fuel.getCount() == 1, "Fuel cap must prevent waste and clamp invalid saved values");
        check(!burner.burning() && burner.ignite(), "Fuel load alone stays unlit");
        long expiration = world.getGameTime() + AlchemicalBurnerBlockEntity.FIRE_TICKS;
        server.getWorldData().overworldData().setGameTime(expiration);
        world.getBlockState(burnerPos).getBlock().tick(world.getBlockState(burnerPos), world, burnerPos, world.random);
        check(!burner.burning() && !world.getBlockState(burnerPos).getValue(AlchemicalBurnerBlock.LIT)
                && burner.charges() == AlchemicalBurnerBlockEntity.MAX_CHARGES, "Timed extinction must disable heat without consuming remaining fuel");
        var safeMob = net.minecraft.world.entity.EntityType.COW.create(world);
        world.getBlockState(burnerPos).entityInside(world, burnerPos, safeMob);
        check(safeMob.getHealth() == safeMob.getMaxHealth(), "Extinguished burner must not damage entities");
        check(burner.ignite() && burner.burning(), "Expired fire must be relightable");
        empty(world, pos);
        for(int i=0;i<3;i++) interact(player,pos,potion(Potions.AWKWARD));
        int beforeBatch = burner.charges();
        interact(player,pos,new ItemStack(Items.BLAZE_POWDER));
        check(PotionUtils.getPotion(data.getPotion(pos)) == Potions.STRENGTH && burner.charges() == beforeBatch-2,
                "Lisp must calculate two fuel units for a live three-bottle batch");
        empty(world,pos);
        for(int i=0;i<3;i++) interact(player,pos,potion(Potions.AWKWARD));
        var limitedFuel = new CompoundTag(); limitedFuel.putInt("Charges",1); burner.load(limitedFuel); burner.ignite();
        var apple = new ItemStack(Items.GHAST_TEAR);
        interact(player,pos,apple);
        check(apple.getCount()==1 && burner.charges()==1 && PotionUtils.getPotion(data.getPotion(pos))==Potions.AWKWARD
                && data.getIngredient(pos).isEmpty(), "Rejected Lisp policy must not consume fuel, ingredients or change liquid/display");
        interact(player,pos,new ItemStack(Items.GLASS_BOTTLE));
        interact(player,pos,apple);
        check(apple.isEmpty() && burner.charges()==0 && PotionUtils.getPotion(data.getPotion(pos))==Potions.REGENERATION,
                "The same rule must accept the same ingredient after reducing the live liquid volume");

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
            buf.clear();
            var chunk = new net.minecraft.world.level.ChunkPos(pos);
            var display = new CauldronIngredientSync.Snapshot(world.dimension().location(), chunk.x, chunk.z, true,
                    List.of(new CauldronIngredientSync.Entry(pos.asLong(), new net.minecraft.resources.ResourceLocation("minecraft:blaze_powder"))));
            CauldronIngredientSync.Snapshot.write(display, buf);
            check(display.equals(CauldronIngredientSync.Snapshot.read(buf)), "Visual ingredient snapshots must preserve item, chunk and dimension");
            boolean outsideRejected = false;
            try { new CauldronIngredientSync.Snapshot(world.dimension().location(), chunk.x + 1, chunk.z, false, display.entries()); }
            catch (IllegalArgumentException expected) { outsideRejected = true; }
            check(outsideRejected, "Ingredient snapshot must reject positions outside its chunk");
            buf.clear();
            buf.writeUtf(world.dimension().location().toString(), 256); buf.writeInt(chunk.x); buf.writeInt(chunk.z);
            buf.writeBoolean(false); buf.writeVarInt(65);
            boolean displayLimit = false;
            try { CauldronIngredientSync.Snapshot.read(buf); } catch (IllegalArgumentException expected) { displayLimit = true; }
            check(displayLimit, "Ingredient snapshot size must be bounded before allocation");
        } finally { buf.release(); }
        return "PASS loaded Lisp recipes\nPASS unchanged vanilla potion and custom NBT roundtrip\nPASS capacity, heat, consumption and vanilla outputs\nPASS dropped ingredients and heat sources\nPASS cleanup, vanilla water and blood isolation\nPASS legacy save migration and mixed effects\nPASS burner fueling, high heat, fuel accounting and exhaustion\nPASS burner loot and actual re-placement with preserved fuel\nPASS bounded JEI recipe synchronization\nPASS\n";
    }
}
