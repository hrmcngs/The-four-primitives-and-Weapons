package the_four_primitives_and_weapons.brewing;

import java.nio.charset.StandardCharsets;
import java.util.*;
import the_four_primitives_and_weapons.ai.lisp.FunctionalLisp;
import the_four_primitives_and_weapons.ai.lisp.LispInterpreter;

/** A Lisp program generates JEI reactions and evaluates a pure policy against each live batch. */
public final class CauldronBrewingScript {
    public static final int MAX_BYTES = 16384;
    /** Only individual Minecraft queries; enumeration and filtering belong to Lisp. */
    public interface RecipeAccess {
        List<String> registryPage(String registry, int offset);
        boolean isIngredient(String item);
        List<Object> output(String potion, String ingredient);
    }
    public record HeatContext(boolean burnerBurning, boolean fire, boolean magma, boolean lava, boolean campfireLit) {}
    public record Recipe(String potion, String ingredient, String result, int heat) {
        public Recipe { if (heat < 1 || heat > 2) throw new IllegalArgumentException("Heat must be 1 or 2"); }
    }
    public record Context(int heat, int volume, int fuel, int requiredHeat, int stirs, int heatTicks) {
        public Context(int heat, int volume, int fuel, int requiredHeat) { this(heat, volume, fuel, requiredHeat, 0, 0); }
        public Context {
            if (heat<0 || heat>2 || volume<1 || volume>3 || fuel<0 || fuel>4096 || requiredHeat<1 || requiredHeat>2 || stirs<0 || stirs>64 || heatTicks<0 || heatTicks>12000)
                throw new IllegalArgumentException("Invalid brewing context");
        }
    }
    public record Decision(boolean allowed, int fuelCost) {
        public Decision { if(fuelCost<0 || fuelCost>64) throw new IllegalArgumentException("Invalid fuel cost"); }
    }
    private record Key(String potion, String ingredient) {}
    private final Map<Key, Recipe> recipes;
    private final FunctionalLisp program;
    private final Object policy, heatPolicy, processPolicy, planPolicy, mixedPolicy;
    private CauldronBrewingScript(Map<Key, Recipe> recipes, FunctionalLisp program, Object policy, Object heatPolicy, Object processPolicy, Object planPolicy, Object mixedPolicy) {
        this.recipes = Collections.unmodifiableMap(new LinkedHashMap<>(recipes)); this.program = program; this.policy = policy; this.heatPolicy = heatPolicy; this.processPolicy = processPolicy; this.planPolicy = planPolicy; this.mixedPolicy = mixedPolicy;
    }
    public int heatLevel(HeatContext context) {
        return heatPolicy == null ? 0 : FunctionalLisp.integer(program.invoke(heatPolicy, List.of(context)), 0, 2);
    }
    public Collection<Recipe> recipes() { return recipes.values(); }
    public String result(String potion, String ingredient) {
        var recipe = recipe(potion,ingredient); return recipe == null ? null : recipe.result();
    }
    public Recipe recipe(String potion, String ingredient) { return recipes.get(new Key(potion, ingredient)); }
    public Decision decide(Context context) {
        if (policy == null) return new Decision(false,0);
        Object value = program.invoke(policy,List.of(context));
        if (value == null || Boolean.FALSE.equals(value)) return new Decision(false,0);
        if (!(value instanceof Decision decision)) throw new IllegalArgumentException("on-brew must return accept, reject or nil");
        return decision;
    }
    public boolean mixed(Context context) {
        if(mixedPolicy==null) return false;
        var value=program.invoke(mixedPolicy,List.of(context));
        if(!(value instanceof Boolean flag)) throw new IllegalArgumentException("on-mixed must return a boolean");
        return (Boolean)value;
    }
    public int process(Context context) {
        return processPolicy == null ? 0 : FunctionalLisp.integer(program.invoke(processPolicy,List.of(context)),0,12000);
    }
    /** Lisp chooses a usable reaction chain; Java checks that no input is used twice. */
    public List<Integer> plan(String potion, List<String> items) {
        if(items.isEmpty() || items.size()>8 || planPolicy==null) return null;
        Object value=program.invoke(planPolicy,List.of(potion,List.copyOf(items)));
        if(value==null || Boolean.FALSE.equals(value)) return null;
        if(!(value instanceof List<?> ordered) || ordered.size()>items.size()) throw new IllegalArgumentException("Invalid batch plan");
        if(ordered.isEmpty()) return null;
        var indices=new ArrayList<Integer>(); var used=new boolean[items.size()];
        for(var entry:ordered) {
            String ingredient=id(entry); int index=-1;
            for(int i=0;i<items.size();i++) if(!used[i] && items.get(i).equals(ingredient)) { index=i; break; }
            var row=recipe(potion,ingredient);
            if(index<0 || row==null) throw new IllegalArgumentException("Batch plan must consume each available ingredient once");
            used[index]=true; indices.add(index); potion=row.result();
        }
        return List.copyOf(indices);
    }
    /** Exercise state branches before a datapack replaces the live program. */
    public void validatePolicy() {
        for(int flags=0;flags<32;flags++) heatLevel(new HeatContext((flags&1)!=0,(flags&2)!=0,(flags&4)!=0,(flags&8)!=0,(flags&16)!=0));
        for (int heat=0;heat<=2;heat++) for(int volume=1;volume<=3;volume++) for(int fuel:new int[]{0,1,2,4096})
            for(int required=1;required<=2;required++) { for(int stirs:new int[]{0,3}) for(int ticks:new int[]{0,60}) { var ctx=new Context(heat,volume,fuel,required,stirs,ticks); decide(ctx); process(ctx); mixed(ctx); } }
    }
    public static CauldronBrewingScript compile(String source) {
        return compile(source, new RecipeAccess() {
            public List<String> registryPage(String registry, int offset) { throw new IllegalArgumentException("No brewing host configured"); }
            public boolean isIngredient(String item) { throw new IllegalArgumentException("No brewing host configured"); }
            public List<Object> output(String potion, String ingredient) { throw new IllegalArgumentException("No brewing host configured"); }
        });
    }
    public static CauldronBrewingScript compile(String source, RecipeAccess host) {
        checkStructure(source);
        Object parsed = new LispInterpreter().parse("(seq\n" + source + "\n)");
        var wrapper = form(parsed,"seq");
        if(wrapper.size()!=2) throw new IllegalArgumentException("Expected one cauldron-brewing form");
        var root = form(wrapper.get(1),"cauldron-brewing");
        var program = new FunctionalLisp();
        Map<Key,Recipe> recipes = new LinkedHashMap<>();
        Object[] policy = {null}, heatPolicy = {null}, processPolicy = {null}, planPolicy = {null}, mixedPolicy = {null}; boolean[] loading = {true};
        java.util.function.Consumer<Recipe> addRecipe = recipe -> {
            id(recipe.potion()); id(recipe.ingredient()); id(recipe.result());
            if(recipes.size()>=256) throw new IllegalArgumentException("At most 256 generated reactions");
            if(recipes.putIfAbsent(new Key(recipe.potion(),recipe.ingredient()),recipe)!=null)
                throw new IllegalArgumentException("Duplicate cauldron reaction: "+recipe);
        };
        program.register("registry-page", args -> {
            loading(loading[0], args, 2);
            if (!(args.get(0) instanceof String registry) || !(registry.equals("item") || registry.equals("potion")))
                throw new IllegalArgumentException("Expected item or potion registry");
            var page = host.registryPage(registry, FunctionalLisp.integer(args.get(1), 0, 65536));
            if (page.size() > 512) throw new IllegalArgumentException("Registry page exceeds 512 entries");
            for (var entry : page) id(entry);
            return List.copyOf(page);
        });
        program.register("brewing-ingredient?", args -> {
            loading(loading[0], args, 1); return host.isIngredient(id(args.get(0)));
        });
        program.register("brewing-output", args -> {
            loading(loading[0], args, 2); return host.output(id(args.get(0)), id(args.get(1)));
        });
        program.register("on-heat", args -> {
            if(!loading[0] || heatPolicy[0]!=null || args.size()!=1 || !program.callable(args.get(0)))
                throw new IllegalArgumentException("Expected a single on-heat function during reload");
            heatPolicy[0]=args.get(0); return null;
        });
        program.register("burner-burning?", args -> heatContext(args).burnerBurning());
        program.register("fire?", args -> heatContext(args).fire());
        program.register("magma?", args -> heatContext(args).magma());
        program.register("lava?", args -> heatContext(args).lava());
        program.register("campfire-lit?", args -> heatContext(args).campfireLit());
        program.register("recipe", args -> {
            if(!loading[0]) throw new IllegalArgumentException("Recipes can only be generated during reload");
            if(args.size()!=3 && args.size()!=4) throw new IllegalArgumentException("recipe needs potion, ingredient, result and optional heat");
            int heat = args.size()==4 ? FunctionalLisp.integer(args.get(3),1,2) : 1;
            var recipe = new Recipe(id(args.get(0)),id(args.get(1)),id(args.get(2)),heat);
            addRecipe.accept(recipe);
            return recipe;
        });
        program.register("reaction-result", args -> {
            if(args.size()!=2) throw new IllegalArgumentException("reaction-result needs potion and ingredient");
            var row=recipes.get(new Key(id(args.get(0)),id(args.get(1)))); return row==null ? null : row.result();
        });
        program.register("on-plan", args -> {
            if(!loading[0] || planPolicy[0]!=null || args.size()!=1 || !program.callable(args.get(0)))
                throw new IllegalArgumentException("Expected a single on-plan function during reload");
            planPolicy[0]=args.get(0); return null;
        });
        program.register("on-mixed", args -> {
            if(!loading[0] || mixedPolicy[0]!=null || args.size()!=1 || !program.callable(args.get(0)))
                throw new IllegalArgumentException("Expected a single on-mixed function during reload");
            mixedPolicy[0]=args.get(0); return null;
        });
        program.register("on-process", args -> {
            if(!loading[0] || processPolicy[0]!=null || args.size()!=1 || !program.callable(args.get(0)))
                throw new IllegalArgumentException("Expected a single on-process function during reload");
            processPolicy[0]=args.get(0); return null;
        });
        program.register("stirs", args -> context(args).stirs());
        program.register("heat-ticks", args -> context(args).heatTicks());
        program.register("on-brew", args -> {
            if(!loading[0] || policy[0]!=null || args.size()!=1 || !program.callable(args.get(0)))
                throw new IllegalArgumentException("Expected a single on-brew function during reload");
            policy[0]=args.get(0); return null;
        });
        program.register("accept", args -> { if(args.size()!=1) throw new IllegalArgumentException("accept needs a fuel cost"); return new Decision(true,FunctionalLisp.integer(args.get(0),0,64)); });
        program.register("reject", args -> { if(!args.isEmpty()) throw new IllegalArgumentException("reject takes no arguments"); return new Decision(false,0); });
        program.register("heat", args -> context(args).heat());
        program.register("volume", args -> context(args).volume());
        program.register("fuel", args -> context(args).fuel());
        program.register("required-heat", args -> context(args).requiredHeat());
        var sequence = new ArrayList<Object>(); sequence.add(new LispInterpreter.Symbol("seq")); sequence.addAll(root.subList(1,root.size()));
        program.evaluate(sequence);
        loading[0]=false; program.freeze();
        var result = new CauldronBrewingScript(recipes,program,policy[0],heatPolicy[0],processPolicy[0],planPolicy[0],mixedPolicy[0]);
        result.validatePolicy();
        return result;
    }
    private static void loading(boolean loading, List<Object> args, int size) {
        if (!loading || args.size() != size) throw new IllegalArgumentException("Registry queries are reload-only and require exactly " + size + " arguments");
    }
    private static HeatContext heatContext(List<Object> args) {
        if(args.size()!=1 || !(args.get(0) instanceof HeatContext ctx)) throw new IllegalArgumentException("Expected heat context");
        return (HeatContext)args.get(0);
    }
    private static Context context(List<Object> args) {
        if(args.size()!=1 || !(args.get(0) instanceof Context ctx)) throw new IllegalArgumentException("Expected brewing context"); return (Context)args.get(0);
    }
    private static String id(Object value) {
        if(!(value instanceof String id) || id.length()>256 || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new IllegalArgumentException("Expected a namespaced registry ID"); return id;
    }
    private static List<?> form(Object value,String name) {
        if(!(value instanceof List<?> list) || list.isEmpty() || !(list.get(0) instanceof LispInterpreter.Symbol symbol) || !symbol.name.equals(name))
            throw new IllegalArgumentException("Expected "+name+" form"); return list;
    }
    private static void checkStructure(String source) {
        if(source.getBytes(StandardCharsets.UTF_8).length>MAX_BYTES) throw new IllegalArgumentException("Brewing Lisp exceeds 16 KiB");
        int depth=0,forms=0; boolean quoted=false,comment=false;
        for(int i=0;i<source.length();i++) {
            char c=source.charAt(i);
            if(c=='\n' || c=='\r') comment=false;
            if(comment) continue;
            if(quoted) { if(c=='\\') throw new IllegalArgumentException("Escapes are not supported in this DSL"); if(c=='\"') quoted=false; continue; }
            if(c==';') { comment=true; continue; }
            if(c=='\"') { quoted=true; continue; }
            if(c=='(' && (++depth>48 || ++forms>2048)) throw new IllegalArgumentException("Brewing Lisp too complex");
            if(c==')' && --depth<0) throw new IllegalArgumentException("Unexpected closing parenthesis");
        }
        if(quoted || depth!=0) throw new IllegalArgumentException("Unclosed brewing expression");
    }
}
