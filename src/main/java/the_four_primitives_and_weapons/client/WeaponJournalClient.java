package the_four_primitives_and_weapons.client;

import net.minecraft.client.Minecraft;
import the_four_primitives_and_weapons.client.screens.WeaponJournalScreen;
import the_four_primitives_and_weapons.journal.WeaponJournalPackets;

/** Keeps Screen references out of packet handlers verified on dedicated servers. */
public final class WeaponJournalClient {
    public static void open(WeaponJournalPackets.Open message) {
        Minecraft.getInstance().setScreen(new WeaponJournalScreen(message));
    }
    public static void details(WeaponJournalPackets.Details message) {
        if (Minecraft.getInstance().screen instanceof WeaponJournalScreen journal) journal.applyDetails(message);
    }
    public static void discovered(WeaponJournalPackets.Discovered message) {
        var toasts = Minecraft.getInstance().getToasts();
        var toast = toasts.getToast(WeaponJournalDiscoveryToast.class, net.minecraft.client.gui.components.toasts.Toast.NO_TOKEN);
        if (toast == null) toasts.addToast(new WeaponJournalDiscoveryToast(message.id()));
        else toast.add(message.id());
    }
    private WeaponJournalClient() {}
}
