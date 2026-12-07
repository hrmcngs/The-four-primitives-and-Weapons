package the_four_primitives_and_weapons.brewing;

import java.util.*;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.*;
import net.minecraftforge.server.ServerLifecycleHooks;
import the_four_primitives_and_weapons.TheFourPrimitivesAndWeaponsMod;

@Mod.EventBusSubscriber(modid = "the_four_primitives_and_weapons")
public final class CauldronBrewingSync {
    public record Snapshot(List<CauldronBrewingScript.Recipe> recipes) {
        public Snapshot {
            if (recipes.size() > 256) throw new IllegalArgumentException("Too many brewing recipes");
            recipes = List.copyOf(recipes);
        }
        public static Snapshot read(FriendlyByteBuf buf) {
            int count = buf.readVarInt();
            if (count < 0 || count > 256) throw new IllegalArgumentException("Invalid brewing recipe count");
            List<CauldronBrewingScript.Recipe> rows = new ArrayList<>(count);
            for (int i = 0; i < count; i++) rows.add(new CauldronBrewingScript.Recipe(
                    new ResourceLocation(buf.readUtf(256)).toString(), new ResourceLocation(buf.readUtf(256)).toString(),
                    new ResourceLocation(buf.readUtf(256)).toString(), buf.readUnsignedByte()));
            return new Snapshot(rows);
        }
        public static void write(Snapshot snapshot, FriendlyByteBuf buf) {
            buf.writeVarInt(snapshot.recipes.size());
            for (var recipe : snapshot.recipes) {
                buf.writeUtf(recipe.potion(), 256); buf.writeUtf(recipe.ingredient(), 256); buf.writeUtf(recipe.result(), 256); buf.writeByte(recipe.heat());
            }
        }
        public static void handle(Snapshot snapshot, Supplier<NetworkEvent.Context> supplier) {
            var context = supplier.get();
            if (context.getDirection() == NetworkDirection.PLAY_TO_CLIENT) context.enqueueWork(() ->
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                            the_four_primitives_and_weapons.client.CauldronBrewingClientRecipes.apply(snapshot.recipes)));
            context.setPacketHandled(true);
        }
    }
    public static void toPlayer(ServerPlayer player) {
        TheFourPrimitivesAndWeaponsMod.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(() -> player),
                new Snapshot(List.copyOf(CauldronBrewingReload.current().recipes())));
    }
    public static void reload() {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) server.execute(() -> server.getPlayerList().getPlayers().forEach(CauldronBrewingSync::toPlayer));
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) toPlayer(player);
    }
    @SubscribeEvent public static void watch(net.minecraftforge.event.level.ChunkWatchEvent.Watch event) {
        CauldronIngredientSync.watch(event);
    }
    @Mod.EventBusSubscriber(modid = "the_four_primitives_and_weapons", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void register(FMLCommonSetupEvent event) {
            TheFourPrimitivesAndWeaponsMod.addNetworkMessage(Snapshot.class, Snapshot::write, Snapshot::read, Snapshot::handle);
            TheFourPrimitivesAndWeaponsMod.addNetworkMessage(CauldronIngredientSync.Snapshot.class,
                    CauldronIngredientSync.Snapshot::write, CauldronIngredientSync.Snapshot::read, CauldronIngredientSync.Snapshot::handle);
        }
    }
}
