package the_four_primitives_and_weapons.surface;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** One JSON per building, discovered across datapack namespaces. No Java registration per NBT. */
@Mod.EventBusSubscriber(modid = "the_four_primitives_and_weapons")
public final class SurfaceBuildings extends SimplePreparableReloadListener<Map<ResourceLocation, SurfaceBuildings.Definition>> {
    public record Definition(ResourceLocation id, ResourceLocation template, ResourceLocation dimension,
                             boolean natural, TerrainRules rules) {}
    private static volatile Map<ResourceLocation, Definition> current = Map.of();
    public static Map<ResourceLocation, Definition> current() { return current; }
    private static String read(net.minecraft.server.packs.resources.Resource resource) throws java.io.IOException {
        try (var input = resource.open()) {
            byte[] bytes = input.readNBytes(8193);
            if (bytes.length > 8192) throw new IllegalArgumentException("Building resource exceeds 8 KiB");
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }
    @SubscribeEvent public static void register(AddReloadListenerEvent event) { event.addListener(new SurfaceBuildings()); }
    @Override
    protected Map<ResourceLocation, Definition> prepare(ResourceManager manager, ProfilerFiller profiler) {
        try {
            var resources = manager.listResources("surface_buildings", id -> id.getPath().endsWith(".json"));
            if (resources.size() > 128) throw new IllegalArgumentException("At most 128 surface buildings");
            Map<ResourceLocation, Definition> result = new TreeMap<>(Comparator.comparing(ResourceLocation::toString));
            Map<ResourceLocation, TerrainRules> parsedRules = new HashMap<>();
            for (var entry : resources.entrySet()) {
                var file = entry.getKey();
                var id = new ResourceLocation(file.getNamespace(), file.getPath().substring("surface_buildings/".length(), file.getPath().length() - 5));
                var json = JsonParser.parseString(read(entry.getValue())).getAsJsonObject();
                for (String key : json.keySet()) if (!Set.of("template", "rules", "dimension", "natural").contains(key))
                    throw new IllegalArgumentException("Unknown building property: " + key);
                if (json.has("natural") && (!json.get("natural").isJsonPrimitive()
                        || !json.getAsJsonPrimitive("natural").isBoolean()))
                    throw new IllegalArgumentException("natural must be true or false");
                var template = json.has("template") ? new ResourceLocation(json.get("template").getAsString()) : id;
                var dimension = new ResourceLocation(json.has("dimension") ? json.get("dimension").getAsString() : "minecraft:overworld");
                var rulesId = new ResourceLocation(json.has("rules") ? json.get("rules").getAsString()
                        : "the_four_primitives_and_weapons:terrain/default.lisp");
                TerrainRules rules = parsedRules.get(rulesId);
                if (rules == null) {
                    rules = TerrainRules.compile(read(manager.getResource(rulesId)
                            .orElseThrow(() -> new IllegalArgumentException("Missing terrain rules: " + rulesId))));
                    // Evaluate with the real footprint later: a valid formula may index
                    // samples that do not exist in a synthetic one-column smoke test.
                    parsedRules.put(rulesId, rules);
                }
                result.put(id, new Definition(id, template, dimension,
                        json.has("natural") && json.get("natural").getAsBoolean(), rules));
            }
            return Collections.unmodifiableMap(new LinkedHashMap<>(result));
        } catch (Exception exception) {
            LogUtils.getLogger().warn("Could not reload surface buildings; retaining previous definitions", exception);
            return current;
        }
    }
    @Override protected void apply(Map<ResourceLocation, Definition> prepared, ResourceManager manager, ProfilerFiller profiler) {
        current = prepared;
    }
}
