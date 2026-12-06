package the_four_primitives_and_weapons.dungeon;

import com.mojang.brigadier.arguments.LongArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "the_four_primitives_and_weapons")
public final class DungeonPreviewCommand {
    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        for (String action : new String[] {"nbt-preview", "place"}) {
            event.getDispatcher().register(Commands.literal("lispdungeon").requires(source -> source.hasPermission(2))
                    .then(Commands.literal(action).then(Commands.argument("seed", LongArgumentType.longArg())
                            .then(Commands.argument("floor-center", BlockPosArgument.blockPos()).executes(context -> {
                                var source = context.getSource();
                                try {
                                    var plan = DungeonTemplatePlacement.plan(source.getLevel(),
                                            LongArgumentType.getLong(context, "seed"), BlockPosArgument.getBlockPos(context, "floor-center"));
                                    if (action.equals("place")) {
                                        int count = DungeonTemplatePlacement.place(source.getLevel(), plan);
                                        source.sendSuccess(() -> Component.literal("Placed " + count + " NBT rooms and connecting corridors"), true);
                                    } else {
                                        source.sendSuccess(() -> Component.literal("NBT plan: " + plan.layout().rooms().size() + " rooms, "
                                                + plan.pieces().size() + " pieces (no blocks placed; space checked only by place)"), false);
                                        for (var piece : plan.pieces()) source.sendSuccess(() -> Component.literal(
                                                "template=" + piece.templateIndex() + " " + piece.box()), false);
                                    }
                                    return plan.layout().rooms().size();
                                } catch (java.io.IOException | RuntimeException exception) {
                                    source.sendFailure(Component.literal("NBT dungeon: " + exception.getMessage()));
                                    return 0;
                                }
                            })))));
        }
        event.getDispatcher().register(Commands.literal("lispdungeon").requires(source -> source.hasPermission(2))
                .then(Commands.literal("preview").then(Commands.argument("seed", LongArgumentType.longArg())
                        .executes(context -> {
                            var source = context.getSource();
                            try {
                                var layout = DungeonLayoutReload.current().generate(LongArgumentType.getLong(context, "seed"));
                                source.sendSuccess(() -> Component.literal("Dungeon seed=" + layout.seed()
                                        + ", rooms=" + layout.rooms().size() + " (layout only; no blocks placed)"), false);
                                for (int i = 0; i < layout.rooms().size(); i++) {
                                    var room = layout.rooms().get(i);
                                    String line = "#" + i + " center=(" + room.cell().x() * DungeonLayoutScript.CELL_SIZE
                                            + ", " + room.cell().z() * DungeonLayoutScript.CELL_SIZE + ") size="
                                            + room.width() + "x" + room.depth() + " parent=" + room.parent();
                                    source.sendSuccess(() -> Component.literal(line), false);
                                }
                                return layout.rooms().size();
                            } catch (IllegalArgumentException exception) {
                                source.sendFailure(Component.literal("Dungeon rule error: " + exception.getMessage()));
                                return 0;
                            }
                        }))));
    }
}
