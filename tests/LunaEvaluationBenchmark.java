import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import the_four_primitives_and_weapons.util.LunaBehaviorScript;

/** Focused allocation/timing benchmark; not an in-game FPS measurement. */
public final class LunaEvaluationBenchmark {
    private static volatile double sink;

    private static double run(LunaBehaviorScript script, Map<String, Object> state, int count) {
        double sum = 0;
        for (int i = 0; i < count; i++) {
            sum += script.damage(state) + script.cooldown(state) + script.targetPriority(state);
            sum += script.combinedElementLevel(state, 5, 3);
            if (script.attackEnabled(state)) sum++;
            if (script.preferLunaElement(state)) sum++;
        }
        return sum;
    }

    public static void main(String[] args) throws Exception {
        var script = LunaBehaviorScript.parse(Files.readString(Path.of(args[0])), message -> {
            throw new AssertionError(message);
        });
        Map<String, Object> state = Map.of(
                "owner-health-ratio", 1.0, "owner-attack-delay", 12.5, "target-distance", 10.0,
                "owner-attacked-target", false, "target-attacked-owner", false,
                "luna-element-level", 5, "book-element-level", 3);
        var managementBean = ManagementFactory.getThreadMXBean();
        if (!(managementBean instanceof com.sun.management.ThreadMXBean bean)
                || !bean.isThreadAllocatedMemorySupported()) {
            throw new IllegalStateException("Allocation measurement unavailable on this JVM");
        }
        bean.setThreadAllocatedMemoryEnabled(true);
        for (int i = 0; i < 5; i++) sink = run(script, state, 50_000);
        for (int i = 0; i < 3; i++) {
            long thread = Thread.currentThread().getId();
            long bytes = bean.getThreadAllocatedBytes(thread);
            long start = System.nanoTime();
            sink = run(script, state, 200_000);
            long elapsed = System.nanoTime() - start;
            long allocated = bean.getThreadAllocatedBytes(thread) - bytes;
            // Default rules: 8 damage + 18 cooldown + 1 priority + 6 elements + 2 booleans.
            if (sink != 7_000_000) throw new AssertionError("Unexpected result: " + sink);
            System.out.printf(Locale.ROOT, "%.1f bytes / six rules; %.1f ns / six rules%n",
                    allocated / 200_000.0, elapsed / 200_000.0);
        }
    }
}
