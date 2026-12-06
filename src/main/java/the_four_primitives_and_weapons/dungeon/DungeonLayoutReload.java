package the_four_primitives_and_weapons.dungeon;

import com.mojang.logging.LogUtils;
import java.nio.charset.StandardCharsets;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "the_four_primitives_and_weapons")
public final class DungeonLayoutReload extends SimplePreparableReloadListener<DungeonLayoutScript> {
    private static final ResourceLocation PATH = new ResourceLocation("the_four_primitives_and_weapons", "dungeon/layout.lisp");
    private static volatile DungeonLayoutScript current = DungeonLayoutScript.compile(DungeonLayoutScript.DEFAULT_SOURCE);
    public static DungeonLayoutScript current() { return current; }

    @SubscribeEvent
    public static void register(AddReloadListenerEvent event) { event.addListener(new DungeonLayoutReload()); }

    @Override
    protected DungeonLayoutScript prepare(ResourceManager manager, ProfilerFiller profiler) {
        try {
            var resource = manager.getResource(PATH);
            if (resource.isEmpty()) return DungeonLayoutScript.compile(DungeonLayoutScript.DEFAULT_SOURCE);
            try (var input = resource.get().open()) {
                byte[] bytes = input.readNBytes(DungeonLayoutScript.MAX_SOURCE_BYTES + 1);
                if (bytes.length > DungeonLayoutScript.MAX_SOURCE_BYTES) throw new IllegalArgumentException("Dungeon resource exceeds 8 KiB");
                var script = DungeonLayoutScript.compile(new String(bytes, StandardCharsets.UTF_8));
                // Smoke-check evaluated values as well as syntax; runtime still checks every generation.
                script.generate(0);
                return script;
            }
        } catch (Exception exception) {
            LogUtils.getLogger().warn("Could not load {}; retaining previous dungeon rules", PATH, exception);
            return current;
        }
    }

    @Override
    protected void apply(DungeonLayoutScript prepared, ResourceManager manager, ProfilerFiller profiler) {
        current = prepared;
    }
}
