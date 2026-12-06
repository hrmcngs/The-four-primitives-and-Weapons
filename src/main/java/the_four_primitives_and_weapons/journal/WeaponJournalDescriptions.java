package the_four_primitives_and_weapons.journal;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.*;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "the_four_primitives_and_weapons")
public final class WeaponJournalDescriptions extends SimplePreparableReloadListener<Map<ResourceLocation, WeaponJournalDescriptions.Definition>> {
    public record Definition(String text, String translationKey) {}
    private static final Definition EMPTY = new Definition("", "");
    private static volatile Map<ResourceLocation, Definition> current = Map.of();
    public static String description(ResourceLocation id) { return current.getOrDefault(id, EMPTY).text(); }
    public static String descriptionKey(ResourceLocation id) { return current.getOrDefault(id, EMPTY).translationKey(); }
    public static boolean contains(ResourceLocation id) { return current.containsKey(id); }
    @SubscribeEvent public static void register(AddReloadListenerEvent event) { event.addListener(new WeaponJournalDescriptions()); }
    @Override protected Map<ResourceLocation, Definition> prepare(ResourceManager manager, ProfilerFiller profiler) {
        try {
            var resources = manager.listResources("weapon_journal", id -> id.getPath().endsWith(".json"));
            if (resources.size() > 2048) throw new IllegalArgumentException("Too many journal descriptions");
            Map<ResourceLocation, Definition> result = new HashMap<>();
            for (var file : resources.entrySet()) {
                try (var input = file.getValue().open()) {
                    byte[] bytes = input.readNBytes(8193);
                    if (bytes.length > 8192) throw new IllegalArgumentException("Journal description exceeds 8 KiB");
                    var json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                    var id = new ResourceLocation(json.get("item").getAsString());
                    String text = json.get("description").getAsString();
                    if (text.length() > 2048) throw new IllegalArgumentException("Journal description too long");
                    String key = json.has("description_key") ? json.get("description_key").getAsString() : "";
                    if (!key.isEmpty() && !key.matches("[a-z0-9_.-]{1,256}")) throw new IllegalArgumentException("Invalid journal description translation key");
                    if (result.putIfAbsent(id, new Definition(text, key)) != null) throw new IllegalArgumentException("Duplicate journal item: " + id);
                }
            }
            return Map.copyOf(result);
        } catch (Exception error) {
            LogUtils.getLogger().warn("Could not reload weapon journal descriptions; keeping previous entries", error);
            return current;
        }
    }
    @Override protected void apply(Map<ResourceLocation, Definition> data, ResourceManager manager, ProfilerFiller profiler) { current = data; }
}
