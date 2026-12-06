package the_four_primitives_and_weapons.journal;

import java.util.*;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import the_four_primitives_and_weapons.TheFourPrimitivesAndWeaponsMod;

@Mod.EventBusSubscriber(modid = "the_four_primitives_and_weapons", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class WeaponJournalPackets {
    public record Row(ResourceLocation id, String category, boolean discovered, long day, int hits, int kills) {}
    public record Open(List<Row> rows, int available) {
        public Open { rows = List.copyOf(rows); }
        public static Open read(FriendlyByteBuf buf) {
            int available = buf.readVarInt(), size = buf.readVarInt();
            if (size < 0 || size > WeaponJournalService.MAX_CATALOG || available < size || available > 1_000_000)
                throw new IllegalArgumentException("Invalid journal catalog size");
            List<Row> rows = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                var id = new ResourceLocation(buf.readUtf(256));
                String category = buf.readUtf(64);
                boolean found = buf.readBoolean();
                rows.add(new Row(id, category, found, found ? buf.readVarLong() : 0,
                        found ? buf.readVarInt() : 0, found ? buf.readVarInt() : 0));
            }
            return new Open(rows, available);
        }
        public static void write(Open message, FriendlyByteBuf buf) {
            buf.writeVarInt(message.available); buf.writeVarInt(message.rows.size());
            for (Row row : message.rows) {
                buf.writeUtf(row.id.toString(), 256); buf.writeUtf(row.category, 64); buf.writeBoolean(row.discovered);
                if (row.discovered) { buf.writeVarLong(row.day); buf.writeVarInt(row.hits); buf.writeVarInt(row.kills); }
            }
        }
        public static void handle(Open message, Supplier<NetworkEvent.Context> supplier) {
            var context = supplier.get();
            if (context.getDirection() == NetworkDirection.PLAY_TO_CLIENT) context.enqueueWork(() ->
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                            the_four_primitives_and_weapons.client.WeaponJournalClient.open(message)));
            context.setPacketHandled(true);
        }
    }
    public record Details(ResourceLocation id, String note, String description, String descriptionKey) {
        public static Details read(FriendlyByteBuf buf) { return new Details(new ResourceLocation(buf.readUtf(256)), buf.readUtf(512), buf.readUtf(2048), buf.readUtf(256)); }
        public static void write(Details message, FriendlyByteBuf buf) {
            buf.writeUtf(message.id.toString(), 256); buf.writeUtf(message.note, 512); buf.writeUtf(message.description, 2048);
            buf.writeUtf(message.descriptionKey, 256);
        }
        public static void handle(Details message, Supplier<NetworkEvent.Context> supplier) {
            var context = supplier.get();
            if (context.getDirection() == NetworkDirection.PLAY_TO_CLIENT) context.enqueueWork(() ->
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                            the_four_primitives_and_weapons.client.WeaponJournalClient.details(message)));
            context.setPacketHandled(true);
        }
    }
    public record Action(ResourceLocation id, boolean save, String note) {
        public static Action read(FriendlyByteBuf buf) { return new Action(new ResourceLocation(buf.readUtf(256)), buf.readBoolean(), buf.readUtf(512)); }
        public static void write(Action message, FriendlyByteBuf buf) { buf.writeUtf(message.id.toString(), 256); buf.writeBoolean(message.save); buf.writeUtf(message.note, 512); }
        public static void handle(Action message, Supplier<NetworkEvent.Context> supplier) {
            var context = supplier.get();
            if (context.getDirection() == NetworkDirection.PLAY_TO_SERVER) context.enqueueWork(() -> {
                var player = context.getSender();
                if (player == null) return;
                if (message.save && !WeaponJournalService.saveNote(player, message.id, message.note)) return;
                WeaponJournalService.details(player, message.id);
            });
            context.setPacketHandled(true);
        }
    }
    public record Discovered(ResourceLocation id) {
        public static Discovered read(FriendlyByteBuf buf) { return new Discovered(new ResourceLocation(buf.readUtf(256))); }
        public static void write(Discovered message, FriendlyByteBuf buf) { buf.writeUtf(message.id.toString(), 256); }
        public static void handle(Discovered message, Supplier<NetworkEvent.Context> supplier) {
            var context = supplier.get();
            if (context.getDirection() == NetworkDirection.PLAY_TO_CLIENT) context.enqueueWork(() ->
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                            the_four_primitives_and_weapons.client.WeaponJournalClient.discovered(message)));
            context.setPacketHandled(true);
        }
    }
    @SubscribeEvent public static void register(FMLCommonSetupEvent event) {
        TheFourPrimitivesAndWeaponsMod.addNetworkMessage(Open.class, Open::write, Open::read, Open::handle);
        TheFourPrimitivesAndWeaponsMod.addNetworkMessage(Details.class, Details::write, Details::read, Details::handle);
        TheFourPrimitivesAndWeaponsMod.addNetworkMessage(Action.class, Action::write, Action::read, Action::handle);
        TheFourPrimitivesAndWeaponsMod.addNetworkMessage(Discovered.class, Discovered::write, Discovered::read, Discovered::handle);
    }
}
