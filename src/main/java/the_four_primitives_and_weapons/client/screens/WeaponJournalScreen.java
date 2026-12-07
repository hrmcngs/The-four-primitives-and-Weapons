package the_four_primitives_and_weapons.client.screens;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.glfw.GLFW;
import the_four_primitives_and_weapons.TheFourPrimitivesAndWeaponsMod;
import the_four_primitives_and_weapons.journal.*;

/** Two-page collection index and a separate weapon spread, with no borrowed book textures. */
public final class WeaponJournalScreen extends Screen {
    private static final int INK = 0xFF344837, MUTED = 0xFF73644E;
    private final WeaponJournalPackets.Open snapshot;
    private final List<String> categories = new ArrayList<>();
    private final List<Cell> cells = new ArrayList<>();
    private final Map<ResourceLocation, ItemStack> displayStacks = new HashMap<>();
    private List<String> selectedStats = List.of();
    private List<WeaponJournalPackets.Row> filtered = List.of();
    private record Cell(Button button, WeaponJournalPackets.Row row) {}
    private int bx, by, bw, bh, half, gridRows, page, categoryIndex, tabOffset, mode, detailTab;
    private boolean entryView, loading;
    private String query = "", noteDraft = "", persistedNote = "", descriptionText = "", recipeText = "";
    private EditBox search;
    private MultiLineEditBox notes;
    private TextPane text;
    private Button save, memoTab;
    private WeaponJournalPackets.Row selected;

    public WeaponJournalScreen(WeaponJournalPackets.Open snapshot) {
        super(Component.translatable("item.the_four_primitives_and_weapons.weapon_field_journal"));
        this.snapshot = snapshot;
        categories.add("");
        categories.addAll(snapshot.rows().stream().map(WeaponJournalPackets.Row::category).distinct().sorted().toList());
    }
    @Override protected void init() {
        if (notes != null) noteDraft = notes.getValue();
        notes = null; text = null; search = null; save = null; memoTab = null; cells.clear();
        bw = Math.min(456, width - 64); bh = Math.min(266, height - 56);
        bx = (width - bw) / 2 + 12; by = (height - bh) / 2 - 8; half = bw / 2;
        gridRows = Math.max(1, Math.min(3, (bh - 80) / 48));
        buildBookmarks();
        if (entryView && selected != null) buildEntry(); else buildIndex();
        button("×", bx + bw - 22, by + 5, 16, 16, this::onClose);
    }
    private Button button(String label, int x, int y, int w, int h, Runnable action) {
        var button = addRenderableWidget(new PaperButton(x, y, w, h, Component.literal(label), b -> action.run()));
        if (font.width(label) > w - 6) button.setTooltip(Tooltip.create(Component.literal(label)));
        return button;
    }
    private static String tr(String key, Object... args) { return I18n.get("journal.maw." + key, args); }
    private void buildBookmarks() {
        int visible = Math.max(1, (bh - 38) / 24);
        tabOffset = Math.max(0, Math.min(tabOffset, Math.max(0, categories.size() - visible)));
        for (int i = 0; i < visible && i + tabOffset < categories.size(); i++) {
            int index = i + tabOffset;
            String id = categories.get(index), name = id.isEmpty() ? tr("all_categories") : categoryName(id);
            long total = snapshot.rows().stream().filter(r -> id.isEmpty() || id.equals(r.category())).count();
            long found = snapshot.rows().stream().filter(r -> r.discovered() && (id.isEmpty() || id.equals(r.category()))).count();
            var tab = button(font.plainSubstrByWidth(name, 25), bx - 32, by + 8 + i * 24, 30, 22, () -> {
                saveNote(); entryView = false; categoryIndex = index; page = 0; rebuildWidgets();
            });
            tab.setTooltip(Tooltip.create(Component.literal(name + "  " + found + " / " + total)));
            tab.active = index != categoryIndex || entryView;
        }
        button("↑", bx - 32, by + bh - 25, 14, 18, () -> { tabOffset -= visible; rebuildWidgets(); }).active = tabOffset > 0;
        button("↓", bx - 17, by + bh - 25, 14, 18, () -> { tabOffset += visible; rebuildWidgets(); })
                .active = tabOffset + visible < categories.size();
    }
    private void buildIndex() {
        String kind = categories.get(categoryIndex), needle = query.toLowerCase(Locale.ROOT);
        filtered = snapshot.rows().stream().filter(r -> kind.isEmpty() || kind.equals(r.category()))
                .filter(r -> mode == 0 || (mode == 1) == r.discovered())
                .filter(r -> needle.isBlank() || (r.discovered() && (stack(r).getHoverName().getString().toLowerCase(Locale.ROOT).contains(needle)
                        || r.id().toString().contains(needle)))).toList();
        int perSpread = 6 * gridRows, pages = Math.max(1, (filtered.size() + perSpread - 1) / perSpread);
        page = Math.max(0, Math.min(page, pages - 1));
        int cellWidth = (half - 24) / 3, cellHeight = (bh - 76) / gridRows;
        for (int slot = 0; slot < perSpread; slot++) {
            int index = page * perSpread + slot;
            if (index >= filtered.size()) break;
            var row = filtered.get(index);
            int side = slot / (gridRows * 3), local = slot % (gridRows * 3);
            int x = bx + side * half + 12 + (local % 3) * cellWidth;
            int y = by + 45 + (local / 3) * cellHeight;
            var cell = button("", x, y, cellWidth - 3, cellHeight - 3, () -> openEntry(row));
            cell.setTooltip(Tooltip.create(Component.literal(row.discovered() ? stack(row).getHoverName().getString() : tr("unknown_weapon"))));
            cells.add(new Cell(cell, row));
        }
        button("◀", bx + 12, by + bh - 25, 24, 18, () -> { page--; rebuildWidgets(); }).active = page > 0;
        button("▶", bx + bw - 36, by + bh - 25, 24, 18, () -> { page++; rebuildWidgets(); }).active = page + 1 < pages;
        button(tr(new String[] {"filter.all", "filter.discovered", "filter.unknown"}[mode]), bx + half + 14, by + 22, 76, 16,
                () -> { mode = (mode + 1) % 3; page = 0; rebuildWidgets(); });
        search = addRenderableWidget(new EditBox(font, bx + half - 80, by + bh + 5, 160, 18, Component.translatable("journal.maw.search")));
        search.setMaxLength(64); search.setValue(query); search.setHint(Component.translatable("journal.maw.search_hint"));
        search.setResponder(value -> {
            int cursor = search.getCursorPosition();
            query = value; page = 0; rebuildWidgets();
            search.setFocused(true); setFocused(search); search.moveCursorTo(cursor);
        });
    }
    private void openEntry(WeaponJournalPackets.Row row) {
        saveNote(); selected = row; entryView = true; detailTab = 0;
        notes = null; noteDraft = ""; persistedNote = ""; descriptionText = "";
        recipeText = row.discovered() ? recipes(row) : "";
        selectedStats = row.discovered() ? stats(row) : List.of();
        loading = row.discovered(); rebuildWidgets();
        if (loading) TheFourPrimitivesAndWeaponsMod.PACKET_HANDLER.sendToServer(new WeaponJournalPackets.Action(row.id(), false, ""));
    }
    private void backToIndex() { saveNote(); entryView = false; rebuildWidgets(); }
    private void buildEntry() {
        button(tr("back"), bx + 12, by + bh - 25, 60, 18, this::backToIndex);
        int index = filtered.indexOf(selected);
        button("◀", bx + half - 62, by + bh - 25, 22, 18, () -> openEntry(filtered.get(index - 1))).active = index > 0;
        button("▶", bx + half - 36, by + bh - 25, 22, 18, () -> openEntry(filtered.get(index + 1)))
                .active = index >= 0 && index + 1 < filtered.size();
        if (!selected.discovered()) return;
        int rx = bx + half + 12, rw = bw - half - 26, tabWidth = rw / 3;
        button(tr("tab.description"), rx, by + 43, tabWidth - 2, 18, () -> setDetailTab(0));
        button(tr("tab.recipe"), rx + tabWidth, by + 43, tabWidth - 2, 18, () -> setDetailTab(1));
        memoTab = button(tr("tab.notes"), rx + tabWidth * 2, by + 43, tabWidth - 2, 18, () -> setDetailTab(2));
        text = addRenderableWidget(new TextPane(rx, by + 68, rw, Math.max(20, bh - 102)));
        notes = addRenderableWidget(new MultiLineEditBox(font, rx, by + 68, rw, Math.max(20, bh - 102),
                Component.translatable("journal.maw.notes_hint"), Component.translatable("journal.maw.notes_label")));
        notes.setCharacterLimit(WeaponJournalData.MAX_NOTE); notes.setValue(noteDraft);
        notes.setValueListener(value -> { noteDraft = value; updateDetails(); });
        save = button(tr("save_notes"), rx, by + bh - 25, 88, 18, this::saveNote);
        updateDetails();
    }
    private void setDetailTab(int tab) { detailTab = tab; updateDetails(); }
    private void updateDetails() {
        if (notes == null || text == null || save == null || memoTab == null) return;
        boolean ready = selected != null && selected.discovered() && !loading;
        notes.visible = ready && detailTab == 2; notes.active = notes.visible;
        text.visible = ready && detailTab != 2;
        String content = detailTab == 1 ? recipeText : descriptionText.isBlank()
                ? tr("no_description") : descriptionText;
        text.setText(content);
        boolean dirty = ready && !noteDraft.equals(persistedNote);
        save.active = dirty; memoTab.setMessage(Component.literal(tr(dirty ? "tab.notes_dirty" : "tab.notes")));
    }
    public void applyDetails(WeaponJournalPackets.Details message) {
        if (selected == null || !selected.id().equals(message.id())) return;
        persistedNote = message.note();
        descriptionText = !message.descriptionKey().isEmpty() && I18n.exists(message.descriptionKey())
                ? I18n.get(message.descriptionKey()) : message.description();
        if (loading) {
            noteDraft = message.note();
            if (notes != null) notes.setValue(noteDraft);
        }
        loading = false; updateDetails();
    }
    private void saveNote() {
        if (Minecraft.getInstance().getConnection() == null || selected == null || !selected.discovered() || loading) return;
        if (notes != null) noteDraft = notes.getValue();
        if (!noteDraft.equals(persistedNote))
            TheFourPrimitivesAndWeaponsMod.PACKET_HANDLER.sendToServer(new WeaponJournalPackets.Action(selected.id(), true, noteDraft));
    }
    @Override public void removed() { saveNote(); super.removed(); }
    @Override public void tick() { if (search != null) search.tick(); if (notes != null) notes.tick(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE && entryView) { backToIndex(); return true; }
        return super.keyPressed(key, scan, modifiers);
    }
    @Override public boolean mouseScrolled(double x, double y, double delta) {
        if (super.mouseScrolled(x, y, delta)) return true;
        if (!entryView && x >= bx && x < bx + bw && y >= by && y < by + bh) {
            page += delta > 0 ? -1 : 1; rebuildWidgets(); return true;
        }
        return false;
    }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g); drawBook(g);
        if (entryView && selected != null) renderEntry(g); else renderIndex(g);
        super.render(g, mouseX, mouseY, partialTick);
        for (var cell : cells) {
            Button b = cell.button(); var row = cell.row();
            float centerX = b.getX() + b.getWidth() / 2.0f;
            float centerY = b.getY() + b.getHeight() / 2.0f;
            if (row.discovered()) {
                g.pose().pushPose(); g.pose().translate(centerX - 14, centerY - 14, 0); g.pose().scale(1.75f, 1.75f, 1);
                g.renderItem(stack(row), 0, 0); g.pose().popPose();
            } else g.drawCenteredString(font, "?", (int) centerX, (int) (centerY - font.lineHeight / 2.0f), MUTED);
            String name = row.discovered() ? stack(row).getHoverName().getString() : tr("filter.unknown");
            float nameScale = 0.65f;
            String label = font.plainSubstrByWidth(name, (int) ((b.getWidth() - 8) / nameScale));
            g.pose().pushPose();
            g.pose().translate(centerX, b.getY() + b.getHeight() - 4 - font.lineHeight * nameScale, 0);
            g.pose().scale(nameScale, nameScale, 1);
            g.drawString(font, label, -font.width(label) / 2, 0, INK, false);
            g.pose().popPose();
        }
        if (entryView && selected != null && selected.discovered() && mouseX >= bx + 30 && mouseX < bx + half - 30
                && mouseY >= by + 40 && mouseY < by + 125) g.renderTooltip(font, stack(selected), mouseX, mouseY);
    }
    private void drawBook(GuiGraphics g) {
        g.fill(bx - 6, by - 5, bx + bw + 6, by + bh + 6, 0xFF283D31);
        g.fill(bx - 2, by - 2, bx + bw + 2, by + bh + 2, 0xFFAA926D);
        g.fill(bx, by, bx + half, by + bh, 0xFFF0E5C8);
        g.fill(bx + half, by, bx + bw, by + bh, 0xFFE9DDB9);
        for (int i = 0; i < 4; i++) {
            g.fill(bx + half - 5 + i, by + 2, bx + half - 4 + i, by + bh - 2, 0x18806D51);
            g.fill(bx + half + i, by + 2, bx + half + i + 1, by + bh - 2, 0x18806D51);
        }
        g.fill(bx + 12, by + 38, bx + half - 12, by + 39, 0x55806D51);
        g.fill(bx + half + 12, by + 38, bx + bw - 12, by + 39, 0x55806D51);
    }
    private void renderIndex(GuiGraphics g) {
        String kind = categories.get(categoryIndex);
        String name = kind.isEmpty() ? title.getString() : categoryName(kind);
        g.drawString(font, name, bx + 14, by + 12, INK, false);
        long count = snapshot.rows().stream().filter(r -> r.discovered() && (kind.isEmpty() || kind.equals(r.category()))).count();
        long total = snapshot.rows().stream().filter(r -> kind.isEmpty() || kind.equals(r.category())).count();
        g.drawString(font, tr("progress", count, total), bx + 14, by + 26, MUTED, false);
        g.drawString(font, tr("collection_title"), bx + half + 14, by + 10, INK, false);
        if (filtered.isEmpty()) g.drawWordWrap(font, Component.translatable("journal.maw.no_results"), bx + 20, by + 66, half - 40, MUTED);
        int pages = Math.max(1, (filtered.size() + 6 * gridRows - 1) / (6 * gridRows));
        g.drawCenteredString(font, Integer.toString(page * 2 + 1), bx + half / 2, by + bh - 20, MUTED);
        g.drawCenteredString(font, (page * 2 + 2) + " / " + (pages * 2), bx + half + half / 2, by + bh - 20, MUTED);
        if (snapshot.available() > snapshot.rows().size()) g.drawString(font, tr("catalog_limit"), bx, by - 16, 0xFFFFFFFF, false);
    }
    private void renderEntry(GuiGraphics g) {
        String name = selected.discovered() ? stack(selected).getHoverName().getString() : tr("unknown_weapon");
        g.drawString(font, font.plainSubstrByWidth(name, half - 26), bx + 14, by + 12, INK, false);
        g.drawString(font, categoryName(selected.category()), bx + 14, by + 26, MUTED, false);
        g.drawString(font, tr("entry_title"), bx + half + 14, by + 14, INK, false);
        if (!selected.discovered()) {
            g.drawCenteredString(font, "?", bx + half / 2, by + 76, MUTED);
            g.drawWordWrap(font, Component.translatable("journal.maw.unlock_hint"), bx + half + 16, by + 62, half - 32, MUTED);
            return;
        }
        float scale = Math.min(5, Math.max(1, (bh - 142) / 16f));
        g.pose().pushPose(); g.pose().translate(bx + half / 2f - 8 * scale, by + 45, 0); g.pose().scale(scale, scale, 1);
        g.renderItem(stack(selected), 0, 0); g.pose().popPose();
        int y = by + 53 + (int) (16 * scale);
        for (String line : selectedStats) {
            if (y > by + bh - 38) break;
            g.drawString(font, font.plainSubstrByWidth(line, half - 28), bx + 14, y, MUTED, false); y += 12;
        }
        if (loading) g.drawString(font, tr("loading"), bx + half + 16, by + 76, MUTED, false);
        if (detailTab == 2 && !loading) g.drawString(font, noteDraft.length() + " / 512", bx + bw - 76, by + bh - 21, MUTED, false);
    }
    private List<String> stats(WeaponJournalPackets.Row row) {
        ItemStack stack = stack(row);
        List<String> lines = new ArrayList<>();
        var modifiers = stack.getAttributeModifiers(EquipmentSlot.MAINHAND);
        if (!modifiers.get(Attributes.ATTACK_DAMAGE).isEmpty()) {
            lines.add(tr("stats.attack", String.format(Locale.ROOT, "%.1f", attribute(stack, Attributes.ATTACK_DAMAGE, 1)),
                    String.format(Locale.ROOT, "%.2f", attribute(stack, Attributes.ATTACK_SPEED, 4))));
        }
        if (stack.isDamageableItem()) lines.add(tr("stats.durability", stack.getMaxDamage()));
        lines.add(tr("stats.first_found", row.day() + 1));
        lines.add(tr("stats.combat", row.hits(), row.kills()));
        return lines;
    }
    private static double attribute(ItemStack stack, Attribute attribute, double base) {
        var modifiers = stack.getAttributeModifiers(EquipmentSlot.MAINHAND).get(attribute);
        double value = base, multiplier = 0;
        for (var m : modifiers) if (m.getOperation() == AttributeModifier.Operation.ADDITION) value += m.getAmount();
        for (var m : modifiers) if (m.getOperation() == AttributeModifier.Operation.MULTIPLY_BASE) multiplier += m.getAmount();
        value *= 1 + multiplier;
        for (var m : modifiers) if (m.getOperation() == AttributeModifier.Operation.MULTIPLY_TOTAL) value *= 1 + m.getAmount();
        return value;
    }
    private String recipes(WeaponJournalPackets.Row row) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return "";
        var recipes = mc.level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(r -> r.getResultItem(mc.level.registryAccess()).is(stack(row).getItem())).sorted(Comparator.comparing(r -> r.getId().toString())).toList();
        if (recipes.isEmpty()) return tr("recipe.none");
        StringBuilder result = new StringBuilder(tr("recipe.intro") + "\n\n");
        for (var recipe : recipes.subList(0, Math.min(8, recipes.size()))) {
            result.append(tr("recipe.output", recipe.getResultItem(mc.level.registryAccess()).getCount())).append('\n');
            for (var ingredient : recipe.getIngredients()) {
                var alternatives = ingredient.getItems();
                if (alternatives.length > 0) result.append(tr("recipe.ingredient", alternatives[0].getHoverName().getString()))
                        .append(alternatives.length > 1 ? tr("recipe.alternatives") : "").append('\n');
            }
            result.append('\n');
        }
        if (recipes.size() > 8) result.append(tr("recipe.more", recipes.size() - 8)).append('\n');
        return result.toString();
    }
    private ItemStack stack(WeaponJournalPackets.Row row) {
        return displayStacks.computeIfAbsent(row.id(), id -> {
            var item = ForgeRegistries.ITEMS.getValue(id);
            return new ItemStack(item == null ? Items.BARRIER : item);
        });
    }
    private static String categoryName(String id) {
        String key = "weapon_type.the_four_primitives_and_weapons." + id;
        if (I18n.exists(key)) return I18n.get(key);
        String fallback = "journal.maw.category." + id;
        return I18n.exists(fallback) ? I18n.get(fallback) : id;
    }
    private final class PaperButton extends Button {
        PaperButton(int x, int y, int w, int h, Component label, OnPress action) { super(x, y, w, h, label, action, DEFAULT_NARRATION); }
        @Override protected void renderWidget(GuiGraphics g, int x, int y, float delta) {
            g.fill(getX(), getY(), getX() + width, getY() + height, isHoveredOrFocused() ? 0xFFD7C89F : 0xFFE1D4B0);
            g.fill(getX(), getY() + height - 1, getX() + width, getY() + height, 0x5573644E);
            g.drawCenteredString(font, font.plainSubstrByWidth(getMessage().getString(), Math.max(0, width - 6)),
                    getX() + width / 2, getY() + (height - 8) / 2, active ? INK : MUTED);
        }
    }
    private final class TextPane extends AbstractScrollWidget {
        private String content = "";
        TextPane(int x, int y, int w, int h) { super(x, y, w, h, Component.translatable("journal.maw.information")); }
        void setText(String value) { if (!content.equals(value)) { content = value; setScrollAmount(0); } }
        @Override protected int getInnerHeight() { return font.wordWrapHeight(content, width - 8) + 8; }
        @Override protected double scrollRate() { return font.lineHeight; }
        @Override protected void renderBackground(GuiGraphics g) { g.fill(getX(), getY(), getX() + width, getY() + height, 0xFFE9DDB9); }
        @Override protected void renderContents(GuiGraphics g, int x, int y, float delta) {
            g.drawWordWrap(font, Component.literal(content), getX() + 4, getY() + 4, width - 8, INK);
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
    }
}
