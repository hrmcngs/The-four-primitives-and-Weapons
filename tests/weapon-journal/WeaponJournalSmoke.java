import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.io.*;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.registries.ForgeRegistries;
import the_four_primitives_and_weapons.journal.*;
import the_four_primitives_and_weapons.init.TheFourPrimitivesAndWeaponsModItems;

/** Persistence, event attribution and wire-format checks on a disposable actual Forge server. */
public final class WeaponJournalSmoke {
    private static final class Reader extends FakePlayer {
        int sent;
        Reader(ServerLevel level, String name) {
            super(level, new GameProfile(UUID.randomUUID(), name));
            connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND) {
                @Override public void send(Packet<?> packet) { sent++; }
            }, this);
        }
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    public static String run(MinecraftServer server) throws Exception {
        var world = server.overworld();
        var owner = new Reader(world, "JournalOwner");
        var other = new Reader(world, "JournalOther");
        var id = new ResourceLocation("the_four_primitives_and_weapons", "iron_katana");
        var stack = new ItemStack(Objects.requireNonNull(ForgeRegistries.ITEMS.getValue(id)));
        check(WeaponJournalService.supported(stack), "Iron katana must be catalogued");
        check(!WeaponJournalService.supported(new ItemStack(Items.DIRT)), "Dirt is not a weapon");
        owner.getInventory().setItem(0, stack);
        WeaponJournalService.collectInventory(owner);
        check(owner.sent == 0, "Inventory backfill must not flood discovery notifications");
        var records = WeaponJournalService.data(owner);
        check(records.seen(id.toString()), "Existing inventory must be discovered");
        check(!WeaponJournalService.data(other).seen(id.toString()), "Discoveries must stay private");
        check(WeaponJournalService.saveNote(owner, id, "刀の観察\n" + "a".repeat(600)), "Owner note save");
        check(records.entry(id.toString()).note().length() == 512, "Note bound");
        check(!WeaponJournalService.saveNote(other, id, "spoof"), "Note cannot unlock an undiscovered entry");
        check(WeaponJournalDescriptions.description(id).contains("iron katana"), "English fallback description must load");
        check(WeaponJournalDescriptions.descriptionKey(id).equals("journal.maw.entry.iron_katana"), "Description translation key must load");
        check(server.getCommands().performPrefixedCommand(owner.createCommandSourceStack().withPermission(0), "weaponjournal") == 1,
                "Journal command must work without OP permission");
        check(owner.sent > 0 && other.sent == 0, "Open must send only to the requesting player");
        int sent = owner.sent;
        WeaponJournalService.details(owner, id);
        WeaponJournalService.details(other, id);
        check(owner.sent == sent + 1 && other.sent == 0, "Only discovered details must be sent, to the owner");
        sent = owner.sent;
        WeaponJournalService.discover(owner, new ItemStack(Items.DIAMOND_SWORD));
        check(owner.sent == sent + 1 && other.sent == 0, "New discovery must notify only its owner");
        WeaponJournalService.discover(owner, new ItemStack(Items.DIAMOND_SWORD));
        check(owner.sent == sent + 1, "A repeated discovery must not notify again");
        var book = new ItemStack(TheFourPrimitivesAndWeaponsModItems.WEAPON_FIELD_JOURNAL.get());
        owner.setItemSlot(EquipmentSlot.MAINHAND, book);
        sent = owner.sent;
        var use = book.getItem().use(world, owner, InteractionHand.MAIN_HAND);
        check(use.getResult().consumesAction() && owner.sent == sent + 1, "Right-clicking the book must open its owner's journal");
        check(use.getObject() == book && book.getCount() == 1, "Opening must not consume the book");
        var bookRecipe = server.getRecipeManager().byKey(new ResourceLocation("the_four_primitives_and_weapons", "weapon_field_journal")).orElseThrow();
        check(bookRecipe.getResultItem(server.registryAccess()).is(book.getItem()), "The book must have a loaded crafting recipe");

        owner.setItemSlot(EquipmentSlot.MAINHAND, stack);
        var target = EntityType.ZOMBIE.create(world);
        var melee = world.damageSources().playerAttack(owner);
        WeaponJournalEvents.hit(new LivingDamageEvent(target, melee, 4));
        WeaponJournalEvents.hit(new LivingDamageEvent(target, melee, 0));
        WeaponJournalEvents.hit(new LivingDamageEvent(target, world.damageSources().magic(), 4));
        WeaponJournalEvents.killed(new LivingDeathEvent(target, melee));
        check(records.entry(id.toString()).hits() == 1 && records.entry(id.toString()).kills() == 1,
                "Only positive player melee damage and attributed kills must count");

        var clone = new FakePlayer(world, new GameProfile(owner.getUUID(), "JournalOwner"));
        WeaponJournalEvents.clonePlayer(new PlayerEvent.Clone(clone, owner, true));
        check(WeaponJournalService.data(clone).entry(id.toString()).equals(records.entry(id.toString())), "Death must retain records");
        WeaponJournalService.saveNote(clone, id, "復活後");
        check(!records.entry(id.toString()).note().equals("復活後"), "Clone must deep-copy NBT");
        var bytes = new ByteArrayOutputStream();
        NbtIo.write(owner.getPersistentData(), new DataOutputStream(bytes));
        var restored = NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        var restoredRecords = new WeaponJournalData(restored.getCompound(FakePlayer.PERSISTED_NBT_TAG).getCompound(WeaponJournalService.KEY));
        check(restoredRecords.entry(id.toString()).equals(records.entry(id.toString())), "Save/load NBT roundtrip");

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var message = new WeaponJournalPackets.Open(List.of(
                    new WeaponJournalPackets.Row(id, "sword", true, 3, 4, 1),
                    new WeaponJournalPackets.Row(new ResourceLocation("minecraft", "diamond_sword"), "sword", false, 99, 99, 99)), 2);
            WeaponJournalPackets.Open.write(message, buf);
            var decoded = WeaponJournalPackets.Open.read(buf);
            check(decoded.rows().get(0).equals(message.rows().get(0)), "Discovered row roundtrip");
            check(decoded.rows().get(1).day() == 0 && decoded.rows().get(1).hits() == 0, "Undiscovered stats must not be sent");
            buf.clear(); buf.writeVarInt(4096); buf.writeVarInt(4096);
            boolean rejected = false;
            try { WeaponJournalPackets.Open.read(buf); } catch (IllegalArgumentException expected) { rejected = true; }
            check(rejected, "Oversized catalog must be rejected before allocation");
            buf.clear();
            var action = new WeaponJournalPackets.Action(id, true, "自分のメモ\n二行目");
            WeaponJournalPackets.Action.write(action, buf);
            check(action.equals(WeaponJournalPackets.Action.read(buf)), "Japanese note packet roundtrip");
            buf.clear();
            var discovery = new WeaponJournalPackets.Discovered(id);
            WeaponJournalPackets.Discovered.write(discovery, buf);
            check(discovery.equals(WeaponJournalPackets.Discovered.read(buf)), "Discovery packet roundtrip");
            buf.clear();
            var details = new WeaponJournalPackets.Details(id, "自分のメモ", WeaponJournalDescriptions.description(id), WeaponJournalDescriptions.descriptionKey(id));
            WeaponJournalPackets.Details.write(details, buf);
            check(details.equals(WeaponJournalPackets.Details.read(buf)), "Description translation metadata and private notes must roundtrip independently");
        } finally { buf.release(); }
        return "PASS discoveries and private bounded notes\nPASS datapack description\nPASS non-OP command and private packet delivery\nPASS first-discovery notification without repeats or backfill spam\nPASS book right-click and crafting recipe\nPASS melee attribution\nPASS death clone and NBT save/load\nPASS bounded catalog, note and discovery packets\nPASS\n";
    }
}
