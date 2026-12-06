import java.lang.instrument.Instrumentation;
import java.lang.reflect.Method;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Test-only premain agent. Schedules the smoke test after the disposable server starts. */
public final class ElementDamageCommandSmokeAgent {
    private static void expose(Instrumentation inst, Module from, Module to) {
        if (!from.isNamed()) return;
        Map<String, Set<Module>> packages = new HashMap<>();
        for (String name : from.getPackages()) packages.put(name, Set.of(to));
        inst.redefineModule(from, Set.of(), packages, packages, Set.of(), Map.of());
    }
    public static void premain(String output, Instrumentation inst) {
        Thread thread = new Thread(() -> {
            Object server = null;
            try {
                for (int attempt = 0; attempt < 480; attempt++) {
                    Class<?> hooks = Arrays.stream(inst.getAllLoadedClasses())
                            .filter(c -> c.getName().equals("net.minecraftforge.server.ServerLifecycleHooks")).findFirst().orElse(null);
                    if (hooks != null) {
                        expose(inst, hooks.getModule(), ElementDamageCommandSmokeAgent.class.getModule());
                        server = hooks.getMethod("getCurrentServer").invoke(null);
                        if (server != null) {
                            Method ticks = server.getClass().getMethod("getTickCount");
                            expose(inst, ticks.getDeclaringClass().getModule(), ElementDamageCommandSmokeAgent.class.getModule());
                            if (((Number) ticks.invoke(server)).intValue() >= 5) break;
                            server = null;
                        }
                    }
                    Thread.sleep(250);
                }
                if (server == null) throw new IllegalStateException("Server startup timed out");
                Object readyServer = server;
                ClassLoader gameLoader = server.getClass().getClassLoader();
                String helperName = System.getProperty("maw.smoke.class", "ElementDamageCommandSmoke");
                var jar = ElementDamageCommandSmokeAgent.class.getProtectionDomain().getCodeSource().getLocation();
                URLClassLoader tests = new URLClassLoader(new java.net.URL[] {jar}, gameLoader) {
                    @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                        if (!name.startsWith(helperName)) return super.loadClass(name, resolve);
                        synchronized (getClassLoadingLock(name)) {
                            Class<?> loaded = findLoadedClass(name);
                            if (loaded == null) loaded = findClass(name);
                            if (resolve) resolveClass(loaded);
                            return loaded;
                        }
                    }
                };
                Set<Module> modules = new HashSet<>();
                for (Class<?> loaded : inst.getAllLoadedClasses()) {
                    String name = loaded.getName();
                    if (name.startsWith("net.minecraft.") || name.startsWith("net.minecraftforge.") || name.startsWith("the_four_primitives_and_weapons."))
                        modules.add(loaded.getModule());
                }
                for (Module module : modules) expose(inst, module, tests.getUnnamedModule());
                Method execute = server.getClass().getMethod("execute", Runnable.class);
                expose(inst, execute.getDeclaringClass().getModule(), ElementDamageCommandSmokeAgent.class.getModule());
                execute.invoke(server, (Runnable) () -> {
                    String result;
                    try {
                        Class<?> smoke = Class.forName(helperName, true, tests);
                        result = (String) smoke.getMethod("run", Class.forName("net.minecraft.server.MinecraftServer", false, gameLoader)).invoke(null, readyServer);
                    } catch (Throwable failure) {
                        StringBuilder trace = new StringBuilder("FAIL\n");
                        for (Throwable cause = failure; cause != null; cause = cause.getCause()) trace.append(cause).append('\n');
                        result = trace.toString();
                    }
                    try { Files.writeString(Path.of(output), result); }
                    catch (Exception failure) { failure.printStackTrace(); }
                    finally {
                        try { readyServer.getClass().getMethod("halt", boolean.class).invoke(readyServer, false); }
                        catch (Exception failure) { failure.printStackTrace(); }
                    }
                });
            } catch (Throwable failure) {
                try { Files.writeString(Path.of(output), "FAIL\n" + failure + "\n"); }
                catch (Exception ignored) { failure.printStackTrace(); }
            }
        }, "element-command-smoke");
        thread.setDaemon(true);
        thread.start();
    }
}
