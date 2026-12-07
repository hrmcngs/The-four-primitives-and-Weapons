package the_four_primitives_and_weapons.ai.lisp;

import java.util.*;
import java.util.function.Function;

/** Lexically scoped, bounded functional Lisp over the existing S-expression parser's AST. */
public final class FunctionalLisp {
    private static final int MAX_LIST = 512, MAX_CALL_DEPTH = 48;
    private final Scope globals = new Scope(null);
    private static final class Scope {
        final Scope parent; final Map<String, Object> values = new HashMap<>(); boolean frozen;
        Scope(Scope parent) { this.parent = parent; }
        Object get(String name) {
            if (values.containsKey(name)) return values.get(name);
            if (parent != null) return parent.get(name);
            throw new IllegalArgumentException("Undefined Lisp symbol: " + name);
        }
        void define(String name, Object value) {
            if (frozen) throw new IllegalArgumentException("The program environment is frozen");
            values.put(name, value);
        }
    }
    private static final class Budget {
        int left, depth, evalDepth;
        Budget(int steps) { left = steps; }
        void step() { if (--left < 0) throw new IllegalArgumentException("Lisp evaluation step limit exceeded"); }
    }
    @FunctionalInterface private interface Procedure { Object call(List<Object> args, Budget budget); }
    private record Macro(Procedure expansion) {}
    public FunctionalLisp() {
        builtin("+", (a,b) -> numeric(a, 0, false));
        builtin("*", (a,b) -> numeric(a, 1, true));
        builtin("-", (a,b) -> { arity(a, 1, 16); double result = number(a.get(0)); if (a.size() == 1) return -result; for (int i=1;i<a.size();i++) result -= number(a.get(i)); return finite(result); });
        builtin("/", (a,b) -> { arity(a, 2, 2); double divisor = number(a.get(1)); if (divisor == 0) throw new IllegalArgumentException("Division by zero"); return finite(number(a.get(0))/divisor); });
        builtin("=", (a,b) -> { arity(a,2,2); return number(a.get(0)) == number(a.get(1)); });
        builtin("<", (a,b) -> { arity(a,2,2); return number(a.get(0)) < number(a.get(1)); });
        builtin(">", (a,b) -> { arity(a,2,2); return number(a.get(0)) > number(a.get(1)); });
        builtin("<=", (a,b) -> { arity(a,2,2); return number(a.get(0)) <= number(a.get(1)); });
        builtin(">=", (a,b) -> { arity(a,2,2); return number(a.get(0)) >= number(a.get(1)); });
        builtin("ceil", (a,b) -> { arity(a,1,1); return Math.ceil(number(a.get(0))); });
        builtin("equal?", (a,b) -> { arity(a,2,2); return equal(a.get(0),a.get(1),b,0); });
        builtin("not", (a,b) -> { arity(a,1,1); return !truth(a.get(0)); });
        builtin("list", (a,b) -> immutable(a));
        builtin("first", (a,b) -> { arity(a,1,1); var list = list(a.get(0)); return list.isEmpty() ? null : list.get(0); });
        builtin("nth", (a,b) -> { arity(a,2,2); var list = list(a.get(0)); int index = integer(a.get(1),0,MAX_LIST); if (index >= list.size()) throw new IllegalArgumentException("List index out of bounds"); return list.get(index); });
        builtin("rest", (a,b) -> { arity(a,1,1); var list = list(a.get(0)); return immutable(list.subList(Math.min(1,list.size()),list.size())); });
        builtin("length", (a,b) -> { arity(a,1,1); return list(a.get(0)).size(); });
        builtin("append", (a,b) -> { var out = new ArrayList<Object>(); for (var value:a) { out.addAll(list(value)); checkList(out); } return immutable(out); });
        builtin("string-append", (a,b) -> { var out = new StringBuilder(); for(var value:a) { if (!(value instanceof String s)) throw new IllegalArgumentException("Expected string"); out.append(s); if(out.length()>1024) throw new IllegalArgumentException("String exceeds limit"); } return out.toString(); });
        builtin("map", (a,b) -> {
            arity(a,2,2); var out = new ArrayList<Object>();
            for (var value:list(a.get(1))) out.add(apply(a.get(0), Collections.singletonList(value), b));
            return immutable(out);
        });
        builtin("for-each", (a,b) -> { arity(a,2,2); Object result = null; for(var value:list(a.get(1))) result = apply(a.get(0),Collections.singletonList(value),b); return result; });
        builtin("fold", (a,b) -> { arity(a,3,3); Object result = a.get(1); for(var value:list(a.get(2))) result = apply(a.get(0),Arrays.asList(result,value),b); return result; });
    }
    public void register(String name, Function<List<Object>, Object> function) { builtin(name, (args,budget) -> function.apply(args)); }
    private void builtin(String name, Procedure procedure) { globals.define(name, procedure); }
    public void freeze() { globals.frozen = true; }
    public boolean callable(Object value) { return value instanceof Procedure; }
    public Object evaluate(Object ast) { return eval(ast, globals, new Budget(1048576)); }
    public Object invoke(Object function, List<Object> args) { return apply(function, args, new Budget(4096)); }
    private Object eval(Object ast, Scope scope, Budget budget) {
        budget.step();
        if (++budget.evalDepth > 128) throw new IllegalArgumentException("Lisp expansion depth exceeded");
        try { return evalForm(ast,scope,budget); } finally { budget.evalDepth--; }
    }
    private Object evalForm(Object ast, Scope scope, Budget budget) {
        if (ast instanceof LispInterpreter.Symbol symbol) return scope.get(symbol.name);
        if (!(ast instanceof List<?> form)) return ast;
        checkList(form);
        if (form.isEmpty()) return null;
        Object head = form.get(0);
        if (head instanceof LispInterpreter.Symbol symbol) switch (symbol.name) {
            case "quote": arity(form,2,2); return form.get(1);
            case "if": arity(form,3,4); return truth(eval(form.get(1),scope,budget)) ? eval(form.get(2),scope,budget) : form.size()==4 ? eval(form.get(3),scope,budget) : null;
            case "seq": { return sequence(form.subList(1,form.size()),scope,budget); }
            case "and": { Object result=true; for(int i=1;i<form.size();i++) { result=eval(form.get(i),scope,budget); if(!truth(result)) return false; } return result; }
            case "or": { for(int i=1;i<form.size();i++) { Object result=eval(form.get(i),scope,budget); if(truth(result)) return result; } return false; }
            case "lambda": arity(form,3,64); return closure(form.get(1),form.subList(2,form.size()),scope);
            case "define": {
                arity(form,3,64);
                if (form.get(1) instanceof List<?> signature) {
                    if(signature.isEmpty()) throw new IllegalArgumentException("Empty function signature");
                    String name = symbol(signature.get(0));
                    Object function = closure(signature.subList(1,signature.size()),form.subList(2,form.size()),scope);
                    scope.define(name,function); return function;
                }
                arity(form,3,3); Object value=eval(form.get(2),scope,budget); scope.define(symbol(form.get(1)),value); return value;
            }
            case "defmacro": {
                arity(form,4,64); var macro = new Macro(closure(form.get(2),form.subList(3,form.size()),scope));
                scope.define(symbol(form.get(1)),macro); return macro;
            }
            case "let": {
                arity(form,3,64); var local = new Scope(scope);
                for(var binding:list(form.get(1))) { var pair=list(binding); arity(pair,2,2); local.define(symbol(pair.get(0)),eval(pair.get(1),scope,budget)); }
                return sequence(form.subList(2,form.size()),local,budget);
            }
        }
        Object function = eval(head,scope,budget);
        if (function instanceof Macro macro) {
            Object expanded = apply(macro.expansion(),new ArrayList<>(form.subList(1,form.size())),budget);
            return eval(expanded,scope,budget);
        }
        var args = new ArrayList<Object>();
        for(int i=1;i<form.size();i++) args.add(eval(form.get(i),scope,budget));
        return apply(function,args,budget);
    }
    private Procedure closure(Object params, List<?> body, Scope captured) {
        var names = list(params).stream().map(FunctionalLisp::symbol).toList();
        if(names.size()>16 || new HashSet<>(names).size()!=names.size()) throw new IllegalArgumentException("Invalid function parameters");
        return (args,budget) -> {
            arity(args,names.size(),names.size()); var local=new Scope(captured);
            for(int i=0;i<names.size();i++) local.define(names.get(i),args.get(i));
            return sequence(body,local,budget);
        };
    }
    private Object apply(Object value, List<Object> args, Budget budget) {
        budget.step();
        if (!(value instanceof Procedure function)) throw new IllegalArgumentException("Expected a function");
        if (++budget.depth > MAX_CALL_DEPTH) throw new IllegalArgumentException("Lisp call depth exceeded");
        try { return function.call(args,budget); } finally { budget.depth--; }
    }
    private Object sequence(List<?> forms, Scope scope, Budget budget) { Object result=null; for(var form:forms) result=eval(form,scope,budget); return result; }
    private static boolean truth(Object value) { return value!=null && !Boolean.FALSE.equals(value); }
    private static String symbol(Object value) { if(value instanceof LispInterpreter.Symbol s) return s.name; throw new IllegalArgumentException("Expected symbol"); }
    private static List<?> list(Object value) { if(value instanceof List<?> list) { checkList(list); return list; } throw new IllegalArgumentException("Expected list"); }
    private static void checkList(List<?> list) { if(list.size()>MAX_LIST) throw new IllegalArgumentException("List exceeds limit"); }
    private static List<?> immutable(List<?> values) { checkList(values); return Collections.unmodifiableList(new ArrayList<>(values)); }
    private static void arity(List<?> args,int min,int max) { if(args.size()<min || args.size()>max) throw new IllegalArgumentException("Wrong argument count"); }
    private static double finite(double value) { if(!Double.isFinite(value)) throw new IllegalArgumentException("Non-finite number"); return value; }
    private static double number(Object value) { if(value instanceof Number n) return finite(n.doubleValue()); throw new IllegalArgumentException("Expected number"); }
    public static int integer(Object value,int min,int max) {
        double n=number(value); if(n<min || n>max || n!=Math.floor(n)) throw new IllegalArgumentException("Expected integer in ["+min+", "+max+"]"); return (int)n;
    }
    private static double numeric(List<Object> args,double start,boolean multiply) { double result=start; for(var value:args) result=finite(multiply ? result*number(value) : result+number(value)); return result; }
    private static boolean equal(Object a,Object b,Budget budget,int depth) {
        budget.step();
        if(a==b) return true;
        if(depth>48) throw new IllegalArgumentException("Comparison nesting exceeds limit");
        if(a instanceof Number && b instanceof Number) return number(a)==number(b);
        if(a instanceof LispInterpreter.Symbol x && b instanceof LispInterpreter.Symbol y) return x.name.equals(y.name);
        if(a instanceof List<?> x && b instanceof List<?> y) {
            if(x.size()!=y.size()) return false;
            for(int i=0;i<x.size();i++) if(!equal(x.get(i),y.get(i),budget,depth+1)) return false;
            return true;
        }
        return Objects.equals(a,b);
    }
}
