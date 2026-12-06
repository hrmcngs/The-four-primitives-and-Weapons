package the_four_primitives_and_weapons.journal;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraft.commands.Commands;

@Mod.EventBusSubscriber(modid = "the_four_primitives_and_weapons")
public final class WeaponJournalEvents {
    @SubscribeEvent public static void pickup(PlayerEvent.ItemPickupEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) WeaponJournalService.discover(player, event.getStack());
    }
    @SubscribeEvent public static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) WeaponJournalService.discover(player, event.getCrafting());
    }
    @SubscribeEvent public static void equip(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) WeaponJournalService.discover(player, event.getTo());
    }
    @SubscribeEvent public static void closed(PlayerContainerEvent.Close event) {
        if (event.getEntity() instanceof ServerPlayer player) WeaponJournalService.collectInventory(player, true);
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) WeaponJournalService.collectInventory(player);
    }
    @SubscribeEvent public static void clonePlayer(PlayerEvent.Clone event) {
        var old = event.getOriginal().getPersistentData().getCompound(ServerPlayer.PERSISTED_NBT_TAG);
        if (!old.contains(WeaponJournalService.KEY, 10)) return;
        var all = event.getEntity().getPersistentData();
        if (!all.contains(ServerPlayer.PERSISTED_NBT_TAG, 10)) all.put(ServerPlayer.PERSISTED_NBT_TAG, new net.minecraft.nbt.CompoundTag());
        all.getCompound(ServerPlayer.PERSISTED_NBT_TAG).put(WeaponJournalService.KEY, old.getCompound(WeaponJournalService.KEY).copy());
    }
    private static void count(DamageSource source, boolean kill) {
        if (!source.is(DamageTypes.PLAYER_ATTACK) || !(source.getEntity() instanceof ServerPlayer player)
                || source.getDirectEntity() != player) return;
        var stack = player.getMainHandItem();
        if (!WeaponJournalService.supported(stack)) return;
        var id = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
        WeaponJournalService.data(player).hit(id.toString(), WeaponJournalService.day(player), kill);
    }
    @SubscribeEvent(priority = EventPriority.LOWEST) public static void hit(LivingDamageEvent event) {
        if (event.getAmount() > 0 && Float.isFinite(event.getAmount())) count(event.getSource(), false);
    }
    @SubscribeEvent(priority = EventPriority.LOWEST) public static void killed(LivingDeathEvent event) { count(event.getSource(), true); }
    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("weaponjournal").executes(context -> {
            WeaponJournalService.open(context.getSource().getPlayerOrException());
            return 1;
        }));
    }
}
