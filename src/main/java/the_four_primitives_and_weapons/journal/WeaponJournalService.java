package the_four_primitives_and_weapons.journal;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;
import the_four_primitives_and_weapons.TheFourPrimitivesAndWeaponsMod;
import the_four_primitives_and_weapons.item.ThrowingKnifeItem;
import the_four_primitives_and_weapons.skill.WeaponTypeRegistry;

public final class WeaponJournalService {
    public static final String KEY = "MAW_WeaponJournal";
    public static final int MAX_CATALOG = 2048;
    public static WeaponJournalData data(ServerPlayer player) {
        CompoundTag all = player.getPersistentData();
        if (!all.contains(ServerPlayer.PERSISTED_NBT_TAG, 10)) all.put(ServerPlayer.PERSISTED_NBT_TAG, new CompoundTag());
        CompoundTag persisted = all.getCompound(ServerPlayer.PERSISTED_NBT_TAG);
        if (!persisted.contains(KEY, 10)) persisted.put(KEY, new CompoundTag());
        return new WeaponJournalData(persisted.getCompound(KEY));
    }
    public static boolean supported(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var item = stack.getItem();
        var id = ForgeRegistries.ITEMS.getKey(item);
        return id != null && id.toString().length() <= 256 && (item instanceof SwordItem || item instanceof AxeItem
                || item instanceof BowItem || item instanceof CrossbowItem || item instanceof ShieldItem || item instanceof TridentItem
                || item instanceof ThrowingKnifeItem || WeaponJournalDescriptions.contains(id) || WeaponTypeRegistry.getTypeForItem(stack) != null);
    }
    public static String category(ItemStack stack) {
        var type = WeaponTypeRegistry.getTypeForItem(stack);
        if (type != null && type.getId().length() <= 64) return type.getId();
        Item item = stack.getItem();
        if (item instanceof BowItem || item instanceof CrossbowItem) return "ranged";
        if (item instanceof ShieldItem) return "shield";
        if (item instanceof TridentItem) return "spear";
        if (item instanceof AxeItem) return "axe";
        if (item instanceof SwordItem) return "sword";
        return "other";
    }
    public static void discover(ServerPlayer player, ItemStack stack) {
        discover(player, stack, true);
    }
    private static void discover(ServerPlayer player, ItemStack stack, boolean notify) {
        if (!supported(stack)) return;
        var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (data(player).discover(id.toString(), day(player)) && notify && player.connection != null)
            send(player, new WeaponJournalPackets.Discovered(id));
    }
    public static void collectInventory(ServerPlayer player) {
        collectInventory(player, false);
    }
    public static void collectInventory(ServerPlayer player, boolean notify) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) discover(player, player.getInventory().getItem(i), notify);
    }
    public static long day(ServerPlayer player) { return Math.max(0, player.serverLevel().getServer().overworld().getDayTime() / 24000); }
    public static void open(ServerPlayer player) {
        collectInventory(player);
        var records = data(player);
        var catalog = ForgeRegistries.ITEMS.getValues().stream().filter(item -> supported(new ItemStack(item)))
                .sorted(Comparator.comparing(item -> ForgeRegistries.ITEMS.getKey(item).toString())).toList();
        List<WeaponJournalPackets.Row> rows = new ArrayList<>();
        for (Item item : catalog.subList(0, Math.min(MAX_CATALOG, catalog.size()))) {
            var id = ForgeRegistries.ITEMS.getKey(item);
            var entry = records.entry(id.toString());
            rows.add(new WeaponJournalPackets.Row(id, category(new ItemStack(item)), records.seen(id.toString()), entry.foundDay(), entry.hits(), entry.kills()));
        }
        send(player, new WeaponJournalPackets.Open(rows, catalog.size()));
    }
    public static void details(ServerPlayer player, ResourceLocation id) {
        var record = data(player);
        if (!record.seen(id.toString())) return;
        send(player, new WeaponJournalPackets.Details(id, record.entry(id.toString()).note(),
                WeaponJournalDescriptions.description(id), WeaponJournalDescriptions.descriptionKey(id)));
    }
    public static boolean saveNote(ServerPlayer player, ResourceLocation id, String text) {
        return data(player).note(id.toString(), text);
    }
    private static <T> void send(ServerPlayer player, T message) {
        TheFourPrimitivesAndWeaponsMod.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(() -> player), message);
    }
    private WeaponJournalService() {}
}
