package the_four_primitives_and_weapons.journal;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/** Per-player persistent records. Item IDs, not individual stack UUIDs, define entries. */
public final class WeaponJournalData {
    public static final int MAX_RECORDS = 4096;
    public static final int MAX_NOTE = 512;
    private final CompoundTag root;
    public record Entry(long foundDay, int hits, int kills, String note) {}
    public WeaponJournalData(CompoundTag root) { this.root = root; }
    private static void checkId(String id) {
        var parsed = ResourceLocation.tryParse(id);
        if (id.length() > 256 || parsed == null || !parsed.toString().equals(id))
            throw new IllegalArgumentException("Expected canonical item ID");
    }
    public boolean seen(String id) { return root.contains(id, Tag.TAG_COMPOUND); }
    public boolean discover(String id, long day) {
        checkId(id);
        if (seen(id) || root.size() >= MAX_RECORDS) return false;
        CompoundTag data = new CompoundTag();
        data.putLong("FoundDay", Math.max(0, day));
        root.put(id, data);
        return true;
    }
    public Entry entry(String id) {
        var data = root.getCompound(id);
        return new Entry(Math.max(0, data.getLong("FoundDay")), Math.max(0, data.getInt("Hits")),
                Math.max(0, data.getInt("Kills")), cleanNote(data.getString("Note")));
    }
    public void hit(String id, long day, boolean kill) {
        discover(id, day);
        if (!seen(id)) return;
        var data = root.getCompound(id);
        String key = kill ? "Kills" : "Hits";
        data.putInt(key, (int) Math.min(Integer.MAX_VALUE, (long) Math.max(0, data.getInt(key)) + 1));
    }
    public boolean note(String id, String text) {
        checkId(id);
        if (!seen(id)) return false; // A client cannot discover entries by submitting a note.
        root.getCompound(id).putString("Note", cleanNote(text));
        return true;
    }
    public static String cleanNote(String text) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < text.length() && result.length() < MAX_NOTE; i++) {
            char c = text.charAt(i);
            if (c != '§' && (!Character.isISOControl(c) || c == '\n' || c == '\t')) result.append(c);
        }
        return result.toString();
    }
}
