package the_four_primitives_and_weapons.brewing;

import com.mojang.logging.LogUtils;
import java.nio.charset.StandardCharsets;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.*;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = "the_four_primitives_and_weapons")
public final class CauldronBrewingReload extends SimplePreparableReloadListener<CauldronBrewingScript> {
    private static final ResourceLocation PATH = new ResourceLocation("the_four_primitives_and_weapons", "brewing/cauldron.lisp");
    private static volatile CauldronBrewingScript current = CauldronBrewingScript.compile("(cauldron-brewing)");
    public static CauldronBrewingScript current() { return current; }
    @SubscribeEvent public static void register(AddReloadListenerEvent event) { event.addListener(new CauldronBrewingReload()); }
    @Override protected CauldronBrewingScript prepare(ResourceManager manager, ProfilerFiller profiler) {
        try {
            var resource = manager.getResourceOrThrow(PATH);
            try (var input = resource.open()) {
                byte[] bytes = input.readNBytes(CauldronBrewingScript.MAX_BYTES + 1);
                if (bytes.length > CauldronBrewingScript.MAX_BYTES) throw new IllegalArgumentException("Brewing resource exceeds 16 KiB");
                var script = CauldronBrewingScript.compile(new String(bytes, StandardCharsets.UTF_8), new CauldronBrewingRecipes());
                for (var recipe : script.recipes()) {
                    if (!BuiltInRegistries.POTION.containsKey(new ResourceLocation(recipe.potion()))
                            || !BuiltInRegistries.POTION.containsKey(new ResourceLocation(recipe.result()))
                            || recipe.potion().equals("minecraft:empty") || recipe.result().equals("minecraft:empty")
                            || !ForgeRegistries.ITEMS.containsKey(new ResourceLocation(recipe.ingredient()))
                            || recipe.ingredient().equals("minecraft:air"))
                        throw new IllegalArgumentException("Unknown potion or ingredient in " + recipe);
                }
                return script;
            }
        } catch (Exception error) {
            LogUtils.getLogger().warn("Could not reload {}; retaining previous cauldron recipes", PATH, error);
            return current;
        }
    }
    @Override protected void apply(CauldronBrewingScript script, ResourceManager manager, ProfilerFiller profiler) {
        current = script;
        CauldronBrewingSync.reload();
    }
}
