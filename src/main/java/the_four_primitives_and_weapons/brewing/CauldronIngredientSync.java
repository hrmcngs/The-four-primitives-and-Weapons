package the_four_primitives_and_weapons.brewing;

import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.registries.ForgeRegistries;
import the_four_primitives_and_weapons.TheFourPrimitivesAndWeaponsMod;
import the_four_primitives_and_weapons.world.CauldronPotionData;

/** Chunk-scoped visual IDs only: never sends the NBT of the player's actual ingredient stack. */
public final class CauldronIngredientSync {
    private static final ResourceLocation AIR = new ResourceLocation("minecraft", "air");
    public record Entry(long pos, ResourceLocation item) {}
    public record Snapshot(ResourceLocation dimension, int chunkX, int chunkZ, boolean replace, List<Entry> entries) {
        public Snapshot {
            if (entries.size() > 64) throw new IllegalArgumentException("Too many cauldron displays");
            entries = List.copyOf(entries);
            for (var entry : entries) {
                var pos = BlockPos.of(entry.pos);
                if ((pos.getX() >> 4) != chunkX || (pos.getZ() >> 4) != chunkZ) throw new IllegalArgumentException("Display outside its chunk");
            }
        }
        public static Snapshot read(FriendlyByteBuf buf) {
            var dimension = new ResourceLocation(buf.readUtf(256));
            int x = buf.readInt(), z = buf.readInt(); boolean replace = buf.readBoolean();
            int size = buf.readVarInt();
            if (size < 0 || size > 64) throw new IllegalArgumentException("Invalid display count");
            List<Entry> entries = new ArrayList<>(size);
            for (int i = 0; i < size; i++) entries.add(new Entry(buf.readLong(), new ResourceLocation(buf.readUtf(256))));
            return new Snapshot(dimension, x, z, replace, entries);
        }
        public static void write(Snapshot message, FriendlyByteBuf buf) {
            buf.writeUtf(message.dimension.toString(), 256); buf.writeInt(message.chunkX); buf.writeInt(message.chunkZ);
            buf.writeBoolean(message.replace); buf.writeVarInt(message.entries.size());
            for (var entry : message.entries) { buf.writeLong(entry.pos); buf.writeUtf(entry.item.toString(), 256); }
        }
        public static void handle(Snapshot message, Supplier<NetworkEvent.Context> supplier) {
            var context = supplier.get();
            if (context.getDirection() == NetworkDirection.PLAY_TO_CLIENT) context.enqueueWork(() ->
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                            the_four_primitives_and_weapons.client.CauldronIngredientRenderer.apply(message)));
            context.setPacketHandled(true);
        }
    }
    private static Entry entry(ServerLevel level, BlockPos pos) {
        var stack = CauldronPotionData.get(level).getIngredient(pos);
        return new Entry(pos.asLong(), stack.isEmpty() ? AIR : ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }
    public static void update(ServerLevel level, BlockPos pos) {
        var chunk = new ChunkPos(pos);
        TheFourPrimitivesAndWeaponsMod.PACKET_HANDLER.send(PacketDistributor.TRACKING_CHUNK.with(() -> level.getChunkAt(pos)),
                new Snapshot(level.dimension().location(), chunk.x, chunk.z, false, List.of(entry(level, pos))));
    }
    public static void watch(ChunkWatchEvent.Watch event) {
        var level = event.getLevel(); var chunk = event.getPos();
        var pending = new ArrayList<Entry>(); boolean replace = true;
        for (long key : CauldronPotionData.get(level).ingredientPositions()) {
            var pos = BlockPos.of(key);
            if ((pos.getX() >> 4) != chunk.x || (pos.getZ() >> 4) != chunk.z) continue;
            pending.add(entry(level, pos));
            if (pending.size() == 64) {
                sendChunk(event, pending, replace); pending.clear(); replace = false;
            }
        }
        if (replace || !pending.isEmpty()) sendChunk(event, pending, replace);
    }
    private static void sendChunk(ChunkWatchEvent.Watch event, List<Entry> entries, boolean replace) {
        TheFourPrimitivesAndWeaponsMod.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(event::getPlayer),
                new Snapshot(event.getLevel().dimension().location(), event.getPos().x, event.getPos().z, replace, entries));
    }
}
