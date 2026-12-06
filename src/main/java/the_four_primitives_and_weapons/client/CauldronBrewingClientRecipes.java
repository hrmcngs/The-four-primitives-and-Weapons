package the_four_primitives_and_weapons.client;

import java.util.List;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import the_four_primitives_and_weapons.brewing.CauldronBrewingScript;

/** Only server-synchronized recipes are displayed; no cache survives a server change. */
@Mod.EventBusSubscriber(modid = "the_four_primitives_and_weapons", value = Dist.CLIENT)
public final class CauldronBrewingClientRecipes {
    private static List<CauldronBrewingScript.Recipe> current = List.of();
    public static List<CauldronBrewingScript.Recipe> current() { return current; }
    public static void apply(List<CauldronBrewingScript.Recipe> recipes) {
        current = List.copyOf(recipes);
        if (ModList.get().isLoaded("jei")) the_four_primitives_and_weapons.integration.jei.CauldronBrewingJeiSync.refresh(current);
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { apply(List.of()); }
}
