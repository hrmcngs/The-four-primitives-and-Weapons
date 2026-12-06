package the_four_primitives_and_weapons.surface;

import com.mojang.brigadier.context.CommandContext;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "the_four_primitives_and_weapons")
public final class SurfaceBuildingCommand {
    @SubscribeEvent public static void register(RegisterCommandsEvent event) {
        var root = Commands.literal("surfacebuilding").requires(source -> source.hasPermission(2));
        root.then(Commands.literal("list").executes(context -> {
            var buildings = SurfaceBuildings.current();
            if (buildings.isEmpty()) context.getSource().sendSuccess(() -> Component.literal(
                    "登録済みの建造物はありません。登録JSONを配置して /reload してください。"), false);
            for (var id : buildings.keySet()) {
                var preview = Component.literal(id.toString()).withStyle(ChatFormatting.AQUA).withStyle(style -> style
                        .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/surfacebuilding preview " + id))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("クリックして確認コマンドを入力"))));
                preview.append(Component.literal(" [配置]").withStyle(style -> style
                        .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/surfacebuilding place " + id))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("クリックして配置コマンドを入力")))));
                context.getSource().sendSuccess(() -> preview, false);
            }
            return buildings.size();
        }));
        for (String action : new String[] {"preview", "place"}) {
            root.then(Commands.literal(action).then(Commands.argument("building", ResourceLocationArgument.id())
                    .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(SurfaceBuildings.current().keySet(), builder))
                    .executes(context -> run(context.getSource(), requestedId(context),
                            BlockPos.containing(context.getSource().getPosition()), action.equals("place")))
                    .then(Commands.argument("position", BlockPosArgument.blockPos()).executes(context -> run(
                            context.getSource(), requestedId(context),
                            BlockPosArgument.getBlockPos(context, "position"), action.equals("place"))))));
        }
        event.getDispatcher().register(root);
    }
    static String requestedId(CommandContext<?> context) {
        // Keep Minecraft's resource-ID parser (':' and '/' are valid), but preserve
        // whether the user actually supplied a namespace before its minecraft default.
        return context.getNodes().stream().filter(node -> node.getNode().getName().equals("building"))
                .findFirst().orElseThrow().getRange().get(context.getInput());
    }
    static ResourceLocation resolveId(String input, Set<ResourceLocation> registered) {
        var parsed = ResourceLocation.tryParse(input);
        if (parsed == null) throw new IllegalArgumentException("建造物IDの形式が不正です: " + input);
        if (input.contains(":")) {
            if (registered.contains(parsed)) return parsed;
        } else {
            var matches = registered.stream().filter(id -> id.getPath().equals(input)).sorted().toList();
            if (matches.size() == 1) return matches.get(0);
            if (matches.size() > 1) throw new IllegalArgumentException("同名の建造物があります。完全なIDを指定してください: " + matches);
        }
        throw new IllegalArgumentException("未登録の建造物: " + input + "。/surfacebuilding list のIDをクリックしてください。");
    }

    private static int run(CommandSourceStack source, String input, BlockPos column, boolean place) {
        try {
            var buildings = SurfaceBuildings.current();
            var id = resolveId(input, buildings.keySet());
            var definition = buildings.get(id);
            var plan = SurfacePlacement.plan(source.getLevel(), definition, column.getX(), column.getZ(), 0, false);
            var ground = plan.heights().stream().mapToInt(Integer::intValue).summaryStatistics();
            source.sendSuccess(() -> Component.literal("地形判定: " + (plan.decision().fits() ? "適合" : "不適合")
                    + " / 足元Y=" + ground.getMin() + "〜" + ground.getMax()
                    + " / 高低差=" + (ground.getMax() - ground.getMin())
                    + " / 床Y=" + plan.decision().floorY()
                    + " / 追加土台=" + plan.foundationDepths().stream().mapToInt(Integer::intValue).sum() + "個"
                    + " / 原点=" + plan.origin().toShortString()), false);
            if (place) {
                if (!SurfacePlacement.place(source.getLevel(), plan, RandomSource.create(0)))
                    throw new IllegalArgumentException("NBT placement failed; partial placement may remain");
            } else SurfacePlacement.validate(source.getLevel(), plan);
            source.sendSuccess(() -> Component.literal(place ? "建物と土台を配置しました。" : "この場所に配置できます。確認のみで、ブロックは変更していません。"), place);
            return 1;
        } catch (IllegalArgumentException exception) {
            source.sendFailure(Component.literal("建造物: " + exception.getMessage()));
            return 0;
        }
    }
}
