import java.lang.instrument.Instrumentation;
import java.net.URLClassLoader;
import java.nio.file.*;
import java.util.*;

/** Test-only agent; only controls the separately launched client in its disposable game directory. */
public final class CauldronClientSmokeAgent {
    private static void expose(Instrumentation inst,Module from,Module to) {
        if(!from.isNamed()) return;
        Map<String,Set<Module>> packages=new HashMap<>();
        for(String name:from.getPackages()) packages.put(name,Set.of(to));
        inst.redefineModule(from,Set.of(),packages,packages,Set.of(),Map.of());
    }
    public static void premain(String output,Instrumentation inst) {
        try { Files.writeString(Path.of(output).resolveSibling("client.pid"),Long.toString(ProcessHandle.current().pid())); } catch(Exception ignored) {}
        var worker=new Thread(() -> {
            try {
                Object client=null; Class<?> type=null;
                for(int attempt=0;attempt<1200;attempt++) {
                    var loaded=inst.getAllLoadedClasses();
                    if(Arrays.stream(loaded).noneMatch(c -> c.getName().equals("the_four_primitives_and_weapons.client.CauldronIngredientRenderer"))) { Thread.sleep(250); continue; }
                    type=Arrays.stream(loaded).filter(c -> c.getName().equals("net.minecraft.client.Minecraft")).findFirst().orElse(null);
                    if(type!=null) {
                        expose(inst,type.getModule(),CauldronClientSmokeAgent.class.getModule());
                        client=type.getMethod("getInstance").invoke(null);
                        if(client!=null) {
                            Object screen=type.getField("screen").get(client);
                            if(screen!=null && screen.getClass().getName().equals("net.minecraft.client.gui.screens.TitleScreen")
                                    && type.getMethod("getOverlay").invoke(client)==null) break;
                        }
                    }
                    client=null; Thread.sleep(250);
                }
                if(client==null) throw new IllegalStateException("Client title-screen startup timed out");
                var jar=CauldronClientSmokeAgent.class.getProtectionDomain().getCodeSource().getLocation();
                var loader=new URLClassLoader(new java.net.URL[]{jar},type.getClassLoader()) {
                    @Override protected Class<?> loadClass(String name,boolean resolve) throws ClassNotFoundException {
                        if(!name.startsWith("CauldronClientSmoke")) return super.loadClass(name,resolve);
                        synchronized(getClassLoadingLock(name)) {
                            var type=findLoadedClass(name); if(type==null) type=findClass(name); if(resolve) resolveClass(type); return type;
                        }
                    }
                };
                var modules=new HashSet<Module>();
                for(var loaded:inst.getAllLoadedClasses()) if(loaded.getName().startsWith("net.minecraft.")
                        || loaded.getName().startsWith("net.minecraftforge.") || loaded.getName().startsWith("the_four_primitives_and_weapons.")) modules.add(loaded.getModule());
                for(var module:modules) expose(inst,module,loader.getUnnamedModule());
                final Object ready=client; final Class<?> gameType=type;
                type.getMethod("execute",Runnable.class).invoke(client,(Runnable)() -> {
                    try { Class.forName("CauldronClientSmoke",true,loader).getMethod("install",gameType,String.class).invoke(null,ready,output); }
                    catch(Throwable error) { try { Files.writeString(Path.of(output),"FAIL\n"+error); } catch(Exception ignored) {} }
                });
            } catch(Throwable error) { try { Files.writeString(Path.of(output),"FAIL\n"+error); } catch(Exception ignored) {} }
        },"cauldron-client-test-bootstrap");
        worker.setDaemon(true); worker.start();
        var watchdog=new Thread(() -> {
            try {
                Thread.sleep(360000);
                if(!Files.exists(Path.of(output))) Files.writeString(Path.of(output),"FAIL\nClient automation watchdog expired\n");
                Runtime.getRuntime().halt(1);
            } catch(Exception ignored) {}
        },"cauldron-client-test-watchdog");
        watchdog.setDaemon(true); watchdog.start();
    }
}
