package the_four_primitives_and_weapons.surface;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.util.profiling.InactiveProfiler;

/** Exercise real datapack resource discovery and transactional reload without a game world. */
public final class SurfaceBuildingRegistrationTest {
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private static void rejectsId(String input, Set<ResourceLocation> ids) {
        try {
            SurfaceBuildingCommand.resolveId(input, ids);
            throw new AssertionError("Invalid/ambiguous building ID accepted: " + input);
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains(input) || expected.getMessage().contains("同名"), "Error identifies the requested ID");
        }
    }
    private static Map<ResourceLocation, SurfaceBuildings.Definition> load(Path pack) {
        try (var manager = new MultiPackResourceManager(PackType.SERVER_DATA,
                List.of(new PathPackResources("test-buildings", pack, false)))) {
            var listener = new SurfaceBuildings();
            var result = listener.prepare(manager, InactiveProfiler.INSTANCE);
            listener.apply(result, manager, InactiveProfiler.INSTANCE);
            return result;
        }
    }
    private static void write(Path pack, String path, String text) throws Exception {
        Path file = pack.resolve("data/" + path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }
    public static void main(String[] args) throws Exception {
        Path pack = Files.createTempDirectory("surface-registration-test-");
        try {
            write(pack, "the_four_primitives_and_weapons/terrain/default.lisp", TerrainRules.DEFAULT_SOURCE);
            write(pack, "example/surface_buildings/statue.json", "{\"natural\":true}");
            write(pack, "other/surface_buildings/altar.json", "{\"template\":\"other:buildings/altar\"}");
            var original = load(pack);
            var statueId = new ResourceLocation("example:statue");
            var statue = original.get(statueId);
            check(original.size() == 2, "Discover multiple datapack namespaces");
            check(SurfaceBuildingCommand.resolveId("statue", original.keySet()).equals(statueId), "Short names resolve unique registered IDs");
            check(SurfaceBuildingCommand.resolveId("example:statue", original.keySet()).equals(statueId), "Explicit namespace is preserved");
            rejectsId("minecraft:statue", original.keySet());
            rejectsId("missing", original.keySet());
            rejectsId("Bad:ID", original.keySet());
            var ambiguous = Set.of(statueId, new ResourceLocation("other:statue"));
            rejectsId("statue", ambiguous);
            check(SurfaceBuildingCommand.resolveId("other:statue", ambiguous).equals(new ResourceLocation("other:statue")), "Explicit IDs disambiguate equal short names");
            var exampleId = new ResourceLocation("the_four_primitives_and_weapons:example");
            check(SurfaceBuildingCommand.resolveId("example", Set.of(exampleId)).equals(exampleId), "Built-in example works without long namespace");
            var nested = new ResourceLocation("example:ruins/statue");
            Set<ResourceLocation> commandIds = Set.of(exampleId, nested);
            List<String> parsedInputs = new ArrayList<>();
            var dispatcher = new CommandDispatcher<Object>();
            dispatcher.register(LiteralArgumentBuilder.<Object>literal("surfacebuilding").then(
                    LiteralArgumentBuilder.<Object>literal("preview").then(
                    RequiredArgumentBuilder.<Object, ResourceLocation>argument("building", ResourceLocationArgument.id())
                            .executes(context -> {
                                String input = SurfaceBuildingCommand.requestedId(context);
                                parsedInputs.add(input);
                                SurfaceBuildingCommand.resolveId(input, commandIds);
                                return 1;
                            }))));
            dispatcher.execute("surfacebuilding preview example", new Object());
            dispatcher.execute("surfacebuilding preview the_four_primitives_and_weapons:example", new Object());
            dispatcher.execute("surfacebuilding preview example:ruins/statue", new Object());
            check(parsedInputs.equals(List.of("example", "the_four_primitives_and_weapons:example", "example:ruins/statue")),
                    "Brigadier preserves short, namespaced and nested IDs");
            check(statue.template().equals(statueId) && statue.natural(), "Same-name NBT defaults and opt-in natural generation");
            check(statue.dimension().equals(new ResourceLocation("minecraft:overworld")), "Default dimension");
            var altar = original.get(new ResourceLocation("other:altar"));
            check(altar.template().equals(new ResourceLocation("other:buildings/altar")) && !altar.natural(), "Explicit template and manual default");
            check(statue.rules().evaluate(List.of(64, 66), 2, 1, .01).floorY() == 66, "Resolved Lisp is executable");
            write(pack, "example/surface_buildings/statue.json", "{\"natural\":\"yes\"}");
            check(load(pack).equals(original), "Invalid property type retains previous complete snapshot");
            write(pack, "example/surface_buildings/statue.json", "{\"unknown\":1}");
            check(load(pack).equals(original), "Unknown property retains previous snapshot");
            write(pack, "example/surface_buildings/statue.json", "{\"rules\":\"example:terrain/missing.lisp\"}");
            check(load(pack).equals(original), "Missing Lisp resource retains previous snapshot");
            // Rules that require several real samples must not be rejected by a fake one-sample probe.
            write(pack, "example/terrain/wide.lisp", "(rule fits true) (rule floor-y (nth 1 heights)) (rule spawn true)");
            write(pack, "example/surface_buildings/statue.json", "{\"rules\":\"example:terrain/wide.lisp\"}");
            var updated = load(pack);
            check(updated.get(statueId).rules().evaluate(List.of(64, 65), 2, 1, 0).floorY() == 65, "Validate formulas against real samples");
            Files.delete(pack.resolve("data/example/surface_buildings/statue.json"));
            var removed = load(pack);
            check(!removed.containsKey(statueId) && removed.size() == 1, "Removed registration disappears after reload");
            Files.delete(pack.resolve("data/other/surface_buildings/altar.json"));
            check(load(pack).isEmpty(), "Empty datapack clears registry");
            System.out.println("Surface registration: real datapack discovery, default IDs, Lisp resolution, invalid reload rollback and removal passed");
        } finally {
            try (var paths = Files.walk(pack)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }
}
