package the_four_primitives_and_weapons.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/** One merging toast avoids queuing dozens of popups when multiple weapons are found. */
public final class WeaponJournalDiscoveryToast implements Toast {
    private ResourceLocation id;
    private int count = 1;
    private boolean changed = true;
    private long changedAt;
    public WeaponJournalDiscoveryToast(ResourceLocation id) { this.id = id; }
    public void add(ResourceLocation id) { this.id = id; count++; changed = true; }
    @Override public Visibility render(GuiGraphics g, ToastComponent component, long elapsed) {
        if (changed) { changedAt = elapsed; changed = false; }
        var font = Minecraft.getInstance().font;
        g.fill(0, 0, width(), height(), 0xFF344837);
        g.fill(2, 2, width() - 2, height() - 2, 0xFFE9DDB9);
        var item = ForgeRegistries.ITEMS.getValue(id);
        if (item != null) g.renderItem(new ItemStack(item), 8, 8);
        Component title = Component.translatable("journal.maw.discovered");
        g.drawString(font, title, 30, 6, 0xFF344837, false);
        String name = item == null ? id.toString() : new ItemStack(item).getHoverName().getString();
        if (count > 1) name += " (+" + (count - 1) + ")";
        g.drawString(font, font.plainSubstrByWidth(name, width() - 36), 30, 18, 0xFF61563F, false);
        return elapsed - changedAt >= 5000 * component.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
    }
}
