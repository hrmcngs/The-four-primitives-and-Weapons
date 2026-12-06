import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

/** Runs through the actual ForgeGradle JavaExec action, with no game/bootstrap main. */
public final class RuntimeSnapshotProbe {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) throws Exception {
        Path snapshot = Path.of(System.getProperty("runtime.snapshot.root")).toRealPath();
        String separator = Pattern.quote(File.pathSeparator);
        Set<Path> originals = new HashSet<>();
        for (String path : System.getProperty("runtime.snapshot.originalOutputs").split(separator)) originals.add(Path.of(path).toRealPath());
        String modClasses = System.getenv("MOD_CLASSES");
        check(modClasses != null && !modClasses.contains("{source_roots}"), "MOD_CLASSES must be resolved before subprocess launch");
        List<Path> outputs = new ArrayList<>();
        for (String entry : modClasses.split(separator)) {
            String prefix = "the_four_primitives_and_weapons%%";
            if (!entry.startsWith(prefix)) continue;
            Path output = Path.of(entry.substring(prefix.length())).toRealPath();
            check(output.startsWith(snapshot), "Forge must keep snapshot MOD_CLASSES instead of overwriting it");
            outputs.add(output);
        }
        check(outputs.size() >= 2, "Expected isolated class and resource directories");
        check(outputs.stream().anyMatch(p -> Files.isRegularFile(p.resolve("the_four_primitives_and_weapons/util/CuriosElytraHelper.class"))), "Copied MOD classes exist");
        check(outputs.stream().anyMatch(p -> Files.isRegularFile(p.resolve("META-INF/mods.toml"))), "Copied MOD resources exist");
        Set<Path> classpath = new HashSet<>();
        for (String entry : System.getProperty("java.class.path").split(separator)) {
            File file = new File(entry);
            check(file.equals(file.getCanonicalFile()), "Java classpath must use canonical paths: " + entry);
            Path path = file.toPath();
            check(!originals.contains(path), "Forge must not append original build outputs after doFirst");
            check(classpath.add(path), "Duplicate Java classpath entry: " + path);
        }
        check(classpath.containsAll(outputs), "Snapshot outputs are on the real subprocess classpath");
        String legacyProperty = System.getProperty("legacyClassPath.file");
        check(legacyProperty != null, "Forge legacy classpath property is preserved");
        Path legacy = Path.of(legacyProperty).toRealPath();
        check(legacy.startsWith(snapshot), "Legacy classpath file must be isolated");
        Set<Path> legacyPaths = new HashSet<>();
        for (String entry : Files.readAllLines(legacy)) {
            if (entry.isBlank()) continue;
            File file = new File(entry);
            check(file.equals(file.getCanonicalFile()), "Legacy classpath uses canonical paths");
            check(!originals.contains(file.toPath()) && legacyPaths.add(file.toPath()), "Legacy paths are isolated and unique");
        }
        check(legacyPaths.stream().filter(p -> p.getFileName().toString().startsWith("fmlloader-")).count() == 1, "Exactly one Forge loader");
        String mapping = System.getProperty("mixin.env.refMapRemappingFile");
        check(mapping != null && Path.of(mapping).toRealPath().startsWith(snapshot), "Mixin mappings must remain isolated");
        for (Path source : originals) {
            Path copy = outputs.stream().filter(p -> {
                // Match a class output by its class marker; resources by their descriptor.
                boolean classes = Files.exists(source.resolve("the_four_primitives_and_weapons/util/CuriosElytraHelper.class"));
                return Files.exists(p.resolve(classes ? "the_four_primitives_and_weapons/util/CuriosElytraHelper.class" : "META-INF/mods.toml"));
            }).findFirst().orElseThrow();
            try (var paths = Files.walk(source)) {
                for (Path path : paths.filter(Files::isRegularFile).toList())
                    check(Files.mismatch(path, copy.resolve(source.relativize(path))) == -1, "Snapshot content differs: " + path);
            }
        }
        System.out.println("Runtime snapshot subprocess: resolved MOD_CLASSES, isolated classes/resources/mappings and unique launch paths passed.");
    }
}
