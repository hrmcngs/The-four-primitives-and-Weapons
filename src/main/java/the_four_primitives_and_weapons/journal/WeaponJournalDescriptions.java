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
public final class WeaponJournalDescriptions extends SimplePreparableReloadListener<Map<ResourceLocation, String>> {
    private static volatile Map<ResourceLocation, String> current = Map.of();
    public static String description(ResourceLocation id) { return current.getOrDefault(id, ""); }
    public static boolean contains(ResourceLocation id) { return current.containsKey(id); }
    @SubscribeEvent public static void register(AddReloadListenerEvent event) { event.addListener(new WeaponJournalDescriptions()); }
    @Override protected Map<ResourceLocation, String> prepare(ResourceManager manager, ProfilerFiller profiler) {
        try {
            var resources = manager.listResources("weapon_journal", id -> id.getPath().endsWith(".json"));
            if (resources.size() > 2048) throw new IllegalArgumentException("Too many journal descriptions");
            Map<ResourceLocation, String> result = new HashMap<>();
            for (var file : resources.entrySet()) {
                try (var input = file.getValue().open()) {
                    byte[] bytes = input.readNBytes(8193);
                    if (bytes.length > 8192) throw new IllegalArgumentException("Journal description exceeds 8 KiB");
                    var json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                    var id = new ResourceLocation(json.get("item").getAsString());
                    String text = json.get("description").getAsString();
                    if (text.length() > 2048) throw new IllegalArgumentException("Journal description too long");
                    if (result.putIfAbsent(id, text) != null) throw new IllegalArgumentException("Duplicate journal item: " + id);
                }
            }
            return Map.copyOf(result);
        } catch (Exception error) {
            LogUtils.getLogger().warn("Could not reload weapon journal descriptions; keeping previous entries", error);
            return current;
        }
    }
    @Override protected void apply(Map<ResourceLocation, String> data, ResourceManager manager, ProfilerFiller profiler) { current = data; }
}
