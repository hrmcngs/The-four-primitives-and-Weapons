import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.util.FakePlayer;
import the_four_primitives_and_weapons.damage.*;
import the_four_primitives_and_weapons.entity.DebugMobEntity;
import the_four_primitives_and_weapons.init.CustomEntityInit;

/** Runs on the disposable server's thread, with a fake player that records notifications and packets. */
public final class ElementDamageCommandSmoke {
    static final class Observer extends FakePlayer {
        final List<String> messages = new ArrayList<>();
        int particles;
        Observer(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "ElementSmoke"));
            connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), this) {
                @Override public void send(Packet<?> packet) {
                    if (packet instanceof ClientboundLevelParticlesPacket) particles++;
                }
            };
        }
        @Override public void displayClientMessage(Component text, boolean actionBar) { messages.add(text.getString()); }
        void reset() { messages.clear(); particles = 0; }
    }
    private static void check(boolean value, String reason) { if (!value) throw new AssertionError(reason); }
    public static String run(MinecraftServer server) throws Exception {
        ServerLevel world = server.overworld();
        Observer observer = new Observer(world);
        BlockPos pos = world.getSharedSpawnPos().above(5);
        observer.setPos(pos.getX(), pos.getY(), pos.getZ());
        world.players().add(observer); // Only the local particle recipient list; no network login or real player data.
        List<DebugMobEntity> probes = new ArrayList<>();
        StringBuilder result = new StringBuilder();
        try {
            CommandSourceStack command = observer.createCommandSourceStack().withPermission(4).withSuppressedOutput();
            for (String syntax : List.of("edamage %s 4 fire 2", "damage %s 4 fire 2", "damage %s 4 the_four_primitives_and_weapons:fire",
                    "damage %s 4 the_four_primitives_and_weapons:fire at ~ ~ ~")) {
                var probe = spawn(world, pos, probes);
                observer.reset();
                check(server.getCommands().performPrefixedCommand(command, syntax.formatted(probe.getUUID())) == 1, "Command failed: " + syntax);
                check(probe.isOnFire(), "Fire effect missing: " + syntax);
                check(observer.particles > 0, "Element particle packet missing: " + syntax);
                check(observer.messages.stream().anyMatch(s -> s.contains("属性DmgSrc") && s.contains("FIRE")), "Debug element notification missing: " + syntax);
                result.append("PASS fire effect + particle packets + debug notification: ").append(syntax).append('\n');
                probe.discard();
            }
            // The explicitly requested element must beat a different element on the held weapon.
            ItemStack fireSword = new ItemStack(Items.IRON_SWORD);
            ElementalDamageUtils.setElement(fireSword, ElementType.FIRE, 5);
            observer.setItemSlot(EquipmentSlot.MAINHAND, fireSword);
            var ice = spawn(world, pos, probes);
            observer.reset();
            check(server.getCommands().performPrefixedCommand(command, "edamage " + ice.getUUID() + " 4 ice 3") == 1, "Ice command");
            check(IceElementDamageHandler.frozenMap.containsKey(ice.getUUID()), "Custom ice effect missing");
            check(!ice.isOnFire(), "Held fire element must not override command ice");
            check(observer.particles > 0 && observer.messages.stream().anyMatch(s -> s.contains("ICE") && s.contains("Lv.3")), "Ice metadata/particles");
            result.append("PASS explicit ICE Lv.3, custom freeze and particles override held FIRE\n");
            observer.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            var wind = spawn(world, pos, probes);
            observer.reset();
            check(server.getCommands().performPrefixedCommand(command, "edamage " + wind.getUUID() + " 4 wind 2") == 1, "Wind command");
            check(observer.messages.stream().anyMatch(s -> s.contains("WIND")), "Wind debug notification");
            check(observer.particles > 0, "Wind particles");
            check(observer.messages.stream().map(s -> s.replaceAll("§.", "")).anyMatch(s -> {
                var match = java.util.regex.Pattern.compile("ダメージ: ([0-9.,]+)").matcher(s);
                return match.find() && Double.parseDouble(match.group(1).replace(',', '.')) > 4;
            }), "Wind must apply bonus damage, not only display its name");
            result.append("PASS wind notification and particles\n");
            for (ElementType element : List.of(ElementType.ELECTRIC, ElementType.THUNDER, ElementType.CORROSION,
                    ElementType.HOLY, ElementType.WATER, ElementType.MIASMA, ElementType.BLOOD, ElementType.SOUL, ElementType.SOUL_FIRE)) {
                var probe = spawn(world, pos, probes);
                observer.reset();
                check(server.getCommands().performPrefixedCommand(command,
                        "edamage " + probe.getUUID() + " 4 " + element.getName() + " 2") == 1, "Command for " + element);
                check(observer.particles > 0, "Particle packets for " + element);
                check(observer.messages.stream().anyMatch(s -> s.contains("属性DmgSrc") && s.contains(element.name())), "Debug metadata for " + element);
                result.append("PASS element metadata and particle packets: ").append(element).append('\n');
                probe.discard();
            }
            // Secondary damage already calculated by skills must not inherit a held element again.
            observer.setItemSlot(EquipmentSlot.MAINHAND, fireSword);
            var raw = spawn(world, pos, probes);
            observer.reset();
            var calculatedSource = ModDamageSources.ofElement(world, ElementType.ELECTRIC, observer);
            check(calculatedSource instanceof IElementalDamageSource, "Raw skill source always carries its element");
            check(raw.hurt(calculatedSource, 4), "Already-calculated elemental damage");
            check(!raw.isOnFire() && observer.particles == 0, "Precalculated damage must not trigger equipment or full element pipeline twice");
            result.append("PASS precalculated secondary damage is not reprocessed with held FIRE\n");
            observer.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            var ordinary = spawn(world, pos, probes);
            observer.reset();
            check(server.getCommands().performPrefixedCommand(command, "damage " + ordinary.getUUID() + " 4 minecraft:generic") == 1, "Vanilla damage command");
            check(!ordinary.isOnFire() && observer.particles == 0, "Vanilla generic must not gain an element");
            result.append("PASS vanilla generic remains non-elemental\n");
            var consoleDark = spawn(world, pos, probes);
            check(server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                    "edamage " + consoleDark.getUUID() + " 4 dark 3") == 1, "Console dark damage must not require an attacker");
            result.append("PASS console-origin DARK without null-attacker crash\nPASS\n");
            return result.toString();
        } finally {
            for (var probe : probes) {
                IceElementDamageHandler.clear(probe);
                probe.discard();
            }
            world.players().remove(observer);
        }
    }
    private static DebugMobEntity spawn(ServerLevel level, BlockPos pos, List<DebugMobEntity> probes) {
        var probe = CustomEntityInit.DEBUG_MOB.get().create(level);
        check(probe != null, "Debug mob creation");
        probe.setPos(pos.getX() + 1, pos.getY(), pos.getZ());
        check(level.addFreshEntity(probe), "Debug mob spawn");
        probes.add(probe);
        return probe;
    }
}
