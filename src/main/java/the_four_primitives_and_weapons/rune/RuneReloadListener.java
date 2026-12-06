package the_four_primitives_and_weapons.rune;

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
public final class RuneReloadListener extends SimplePreparableReloadListener<RuneScript> {
    private static final ResourceLocation PATH = new ResourceLocation("the_four_primitives_and_weapons", "rune/on_hit.lisp");
    private static volatile RuneScript current = RuneScript.defaults();

    public static RuneScript current() { return current; }

    @SubscribeEvent
    public static void register(AddReloadListenerEvent event) {
        event.addListener(new RuneReloadListener());
    }

    @Override
    protected RuneScript prepare(ResourceManager manager, ProfilerFiller profiler) {
        try {
            var resource = manager.getResource(PATH);
            if (resource.isEmpty()) return RuneScript.defaults();
            try (var input = resource.get().open()) {
                // Bound allocation before decoding or parsing an untrusted datapack resource.
                byte[] bytes = input.readNBytes(RuneScript.MAX_SOURCE_BYTES + 1);
                if (bytes.length > RuneScript.MAX_SOURCE_BYTES) {
                    throw new IllegalArgumentException("Rune resource exceeds 8 KiB");
                }
                return RuneScript.compile(new String(bytes, StandardCharsets.UTF_8));
            }
        } catch (Exception exception) {
            LogUtils.getLogger().warn("Could not compile {}; retaining previous rune", PATH, exception);
            return current;
        }
    }

    @Override
    protected void apply(RuneScript prepared, ResourceManager manager, ProfilerFiller profiler) {
        current = prepared;
    }
}
