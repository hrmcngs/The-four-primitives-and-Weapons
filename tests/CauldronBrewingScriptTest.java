import java.nio.file.*;
import the_four_primitives_and_weapons.brewing.CauldronBrewingScript;
import the_four_primitives_and_weapons.ai.lisp.FunctionalLisp;
import the_four_primitives_and_weapons.ai.lisp.LispInterpreter;

public final class CauldronBrewingScriptTest {
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
    private static void rejects(String source) {
        try { CauldronBrewingScript.compile(source); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Unexpectedly accepted: " + source);
    }
    public static void main(String[] args) throws Exception {
        String source = Files.readString(Path.of("src/main/resources/data/the_four_primitives_and_weapons/brewing/cauldron.lisp"));
        var imported = java.util.List.of(
                new CauldronBrewingScript.Recipe("minecraft:water", "minecraft:nether_wart", "minecraft:awkward", 1),
                new CauldronBrewingScript.Recipe("minecraft:awkward", "minecraft:sugar", "minecraft:swiftness", 1),
                new CauldronBrewingScript.Recipe("minecraft:strength", "minecraft:glowstone_dust", "minecraft:strong_strength", 1));
        var host = new CauldronBrewingScript.RecipeAccess() {
            public java.util.List<String> registryPage(String registry, int offset) {
                var ids = registry.equals("potion")
                        ? java.util.List.of("minecraft:empty", "minecraft:water", "minecraft:awkward", "minecraft:strength")
                        : java.util.List.of("minecraft:dirt", "minecraft:nether_wart", "minecraft:sugar", "minecraft:glowstone_dust");
                // Deliberately small pages to exercise Lisp's pagination and recursive iteration.
                return ids.subList(Math.min(offset,ids.size()), Math.min(offset+2,ids.size()));
            }
            public boolean isIngredient(String item) { return !item.equals("minecraft:dirt"); }
            public java.util.List<Object> output(String potion, String ingredient) {
                for(var row : imported) if(row.potion().equals(potion) && row.ingredient().equals(ingredient))
                    return java.util.List.of("minecraft:potion",1,row.result(),true);
                return java.util.List.of("minecraft:air",0,"minecraft:empty",false);
            }
        };
        var script = CauldronBrewingScript.compile(source, host);
        check(java.util.List.copyOf(script.recipes()).equals(imported), "Lisp must enumerate, filter and construct reactions from host queries");
        check(script.heatLevel(new CauldronBrewingScript.HeatContext(true,false,false,false,false)) == 2, "Lisp burner heat");
        check(script.heatLevel(new CauldronBrewingScript.HeatContext(false,false,false,false,true)) == 1, "Lisp campfire heat");
        check(script.heatLevel(new CauldronBrewingScript.HeatContext(false,false,false,false,false)) == 0, "Lisp unheated state");
        var changed = CauldronBrewingScript.compile(source.replace("(if (burner-burning? source) 2", "(if (burner-burning? source) 1"), host);
        check(changed.heatLevel(new CauldronBrewingScript.HeatContext(true,false,false,false,false)) == 1,
                "Changing Lisp alone must change heat rules");
        var filtered = CauldronBrewingScript.compile(source.replace("(nth output 3)", "false"), host);
        check(filtered.recipes().isEmpty(), "Recipe adoption must be controlled by Lisp, not the host adapter");
        rejects("(cauldron-brewing (on-heat (lambda (source) 3)))");
        rejects("(cauldron-brewing (on-heat (lambda (source) true)))");
        rejects("(cauldron-brewing (on-brew (lambda (ctx) (registry-page \"item\" 0))))");
        rejects("(cauldron-brewing (import-brewing-recipes))");
        rejects("(cauldron-brewing (on-brew (lambda (ctx) (import-brewing-recipes))))");

        check("minecraft:swiftness".equals(script.result("minecraft:awkward", "minecraft:sugar")), "Awkward + sugar");
        check("minecraft:strong_strength".equals(script.result("minecraft:strength", "minecraft:glowstone_dust")), "Strength upgrade");
        check(script.result("minecraft:awkward", "minecraft:dirt") == null, "Unknown ingredient must not react");
        check(script.result("minecraft:swiftness", "minecraft:sugar") == null, "Order and input potion matter");
        check(script.recipe("minecraft:awkward", "minecraft:blaze_rod") == null, "Non-vanilla shortcuts removed");
        check(script.recipe("minecraft:awkward", "minecraft:sugar").heat() == 1, "Legacy recipes default to normal heat");
        check("minecraft:awkward".equals(script.result("minecraft:water", "minecraft:nether_wart")), "Water starter");
        check(script.decide(new CauldronBrewingScript.Context(2,1,128,2,3,60)).fuelCost() == 1, "Single-bottle runtime cost");
        check(script.decide(new CauldronBrewingScript.Context(2,3,128,2,3,60)).fuelCost() == 2, "Live volume must affect fuel cost");
        check(!script.decide(new CauldronBrewingScript.Context(2,3,1,2,3,60)).allowed(), "Policy must reject insufficient fuel");
        check(script.decide(new CauldronBrewingScript.Context(1,3,0,1,3,60)).allowed(), "Passive heat needs no burner charges");
        check(script.decide(new CauldronBrewingScript.Context(2,1,128,2,3,60)).fuelCost() == 1, "Each invocation must have isolated local state");
        check(!script.decide(new CauldronBrewingScript.Context(1,1,0,1,0,60)).allowed(), "Heat alone cannot replace mixing");
        check(!script.decide(new CauldronBrewingScript.Context(1,1,0,1,3,0)).allowed(), "Mixed ingredients need heating time");
        check(script.process(new CauldronBrewingScript.Context(1,1,0,1,3,0))==6, "Lisp advances heating after mixing");
        check(script.process(new CauldronBrewingScript.Context(0,1,0,1,3,54))==0, "Removing heat resets progress");
        check(script.plan("minecraft:water",java.util.List.of("minecraft:sugar","minecraft:nether_wart")).equals(java.util.List.of(1,0)),
                "Lisp must find the reaction order for multiple ingredients");
        check(script.plan("minecraft:water",java.util.List.of("minecraft:dirt","minecraft:nether_wart")).equals(java.util.List.of(1)),
                "Unusable extra ingredients must not block a usable reaction");
        check(script.mixed(new CauldronBrewingScript.Context(0,1,0,1,3,0)), "Mix completion is independent of heat");
        check(!script.mixed(new CauldronBrewingScript.Context(2,1,100,1,0,0)), "Unstirred materials stay recoverable");
        String row = "(recipe \"minecraft:awkward\" \"minecraft:sugar\" \"minecraft:swiftness\")";
        rejects("(cauldron-brewing " + row + row + ")");
        rejects("(cauldron-brewing) (cauldron-brewing)");
        rejects("(cauldron-brewing " + row);
        rejects("(cauldron-brewing (unknown))");
        rejects("(cauldron-brewing (recipe minecraft:awkward \"minecraft:sugar\" \"minecraft:swiftness\"))");
        rejects("(cauldron-brewing (recipe \"minecraft:Awkward\" \"minecraft:sugar\" \"minecraft:swiftness\"))");
        rejects("(cauldron-brewing (recipe \"minecraft:awkward\" \"minecraft:sugar\" \"minecraft:swiftness\" 3))");
        rejects("(cauldron-brewing (recipe \"minecraft:awkward\" \"minecraft:sugar\" \"minecraft:swiftness\" 1.5))");
        rejects("(cauldron-brewing " + "(".repeat(10) + ")".repeat(10) + ")");
        rejects(";" + "a".repeat(CauldronBrewingScript.MAX_BYTES));
        rejects("(cauldron-brewing (recipe \"unclosed))");
        check(CauldronBrewingScript.compile("; comments\n(cauldron-brewing)\n").recipes().isEmpty(), "Empty pack is valid");
        var parser = new LispInterpreter(); var program = new FunctionalLisp();
        Object closure = program.evaluate(parser.parse("(seq (define (adder x) (lambda (y) (+ x y))) (define add3 (adder 3)) (let ((x 100)) (add3 2)))"));
        check(((Number)closure).intValue()==5, "Closure must capture lexical variables, not the caller's shadowing variables");
        var mapped = (java.util.List<?>)program.evaluate(parser.parse("(map add3 (quote (1 2 3)))"));
        check(mapped.size()==3 && ((Number)mapped.get(2)).intValue()==6, "Functions must be first-class map arguments");
        Object sum = program.evaluate(parser.parse("(fold + 0 (quote (1 2 3 4)))"));
        check(((Number)sum).intValue()==10, "Higher-order fold");
        check(Boolean.TRUE.equals(program.evaluate(parser.parse("(equal? (quote (a b)) (quote (a b)))"))), "Quoted symbols and lists are data");
        Object macro = program.evaluate(parser.parse("(seq (defmacro when (test body) (list (quote if) test body nil)) (when false (/ 1 0)))"));
        check(macro==null, "Macro must expand syntax without prematurely evaluating its body");
        program.freeze();
        boolean frozen=false;
        try { program.evaluate(parser.parse("(define global-change 1)")); } catch(IllegalArgumentException expected) { frozen=true; }
        check(frozen,"Frozen global environment");
        for(String bad:java.util.List.of("(seq (define (loop x) (loop x)) (loop 0))", "(seq (defmacro loop () (list (quote loop))) (loop))")) {
            boolean bounded=false;
            try { new FunctionalLisp().evaluate(parser.parse(bad)); } catch(IllegalArgumentException expected) { bounded=true; }
            check(bounded,"Recursive functions and macro expansion must stop within limits");
        }
        rejects("(cauldron-brewing (on-brew (lambda (ctx) (recipe \"minecraft:awkward\" \"minecraft:sugar\" \"minecraft:swiftness\"))))");
        System.out.println("PASS functional Lisp closures, macros, higher-order functions, generated recipes, live batch policy and limits");
    }
}
