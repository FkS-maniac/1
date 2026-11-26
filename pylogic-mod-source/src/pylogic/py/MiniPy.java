package pylogic.py;

import java.util.*;
import java.util.function.DoubleUnaryOperator;

/**
 * Встроенный лёгкий интерпретатор подмножества Python (дерево замыканий).
 * Поддержка: if/elif/else, while, for in, def (с аргументами по умолчанию), return, break, continue, pass,
 * global, import math/random, числа, строки, списки, словари, кортежи (как списки), арифметика, сравнения,
 * and/or/not, in, is, тернарный оператор, методы list/dict/str. Нет: классов, lambda, срезов, f-строк, kwargs.
 */
public class MiniPy implements PyRuntime{
    /** Хук доступа к атрибутам Java-объектов (например this.x). */
    public static java.util.function.BiFunction<Object, String, Object> attrHook;
    /** Пространство имён (math, random, Items...). */
    public static class Module extends HashMap<String, Object>{}

    // ---------------- контекст выполнения ----------------
    static class Ctx{ int steps, limit, depth; long deadline; }
    static class Env{ Map<String, Object> g; Map<String, Object> l; Set<String> gl; Ctx c; }
    interface Expr{ Object ev(Env e); }
    interface Stmt{ void ex(Env e); }
    static class Flow extends RuntimeException{ Flow(){ super(null, null, false, false); } }
    static class Brk extends Flow{}
    static class Cont extends Flow{}
    static class Ret extends Flow{ final Object v; Ret(Object v){ this.v = v; } }

    private Map<String, Object> g = new HashMap<>();
    private Ctx ctx = new Ctx();
    private Stmt program;
    private boolean hasLoop;
    private final Random rnd = new Random();
    public int timeoutMs = 40;

    // ---------------- интерфейс PyRuntime ----------------
    @Override public String name(){ return "MiniPy"; }
    @Override public void set(String n, Object v){ g.put(n, norm(v)); }

    @Override public void load(String code, Map<String, Object> globals, int stepLimit){
        PySecurity.check(code);
        List<Tok> toks = lex(code);
        Parser ps = new Parser(toks);
        program = ps.module();
        hasLoop = ps.hasLoop;
        g = new HashMap<>();
        installBuiltins();
        for(Map.Entry<String, Object> e : globals.entrySet()) g.put(e.getKey(), e.getValue());
        if(hasLoop) run(program, stepLimit);
    }
    @Override public void setup(int limit){
        Object f = g.get("setup");
        if(f instanceof PyFn) callTop((PyFn)f, limit);
    }
    @Override public void cycle(int limit){
        if(hasLoop) callTop((PyFn)g.get("loop"), limit);
        else run(program, limit);
    }
    private void begin(int limit){ ctx.steps = 0; ctx.limit = limit; ctx.depth = 0; ctx.deadline = System.nanoTime() + timeoutMs * 1_000_000L; }
    private Env topEnv(){ Env e = new Env(); e.g = g; e.c = ctx; return e; }
    private void run(Stmt s, int limit){
        begin(limit);
        try{ s.ex(topEnv()); }
        catch(Ret r){ throw new PyError(0, "'return' outside function"); }
        catch(Flow f){ throw new PyError(0, "'break'/'continue' outside loop"); }
        catch(StackOverflowError so){ throw new PyError(0, "recursion too deep"); }
    }
    private void callTop(PyFn f, int limit){
        begin(limit);
        try{ f.call(); }
        catch(StackOverflowError so){ throw new PyError(0, "recursion too deep"); }
    }

    // ---------------- лексер ----------------
    static class Tok{
        final String type, text; final int line;
        Tok(String type, String text, int line){ this.type = type; this.text = text; this.line = line; }
    }
    static final String[] OPS2 = {"==", "!=", "<=", ">=", "//", "**", "+=", "-=", "*=", "/=", "%="};

    static List<Tok> lex(String src){
        List<Tok> t = new ArrayList<>();
        ArrayDeque<Integer> ind = new ArrayDeque<>();
        ind.push(0);
        String[] lines = src.split("\n", -1);
        int depth = 0;
        for(int ln = 0; ln < lines.length; ln++){
            String s = lines[ln].replace("\r", "").replace("\t", "    ");
            int i = 0;
            if(depth == 0){
                int sp = 0;
                while(sp < s.length() && s.charAt(sp) == ' ') sp++;
                if(sp == s.length() || s.charAt(sp) == '#') continue;
                if(sp > ind.peek()){ ind.push(sp); t.add(new Tok("IN", "", ln + 1)); }
                else while(sp < ind.peek()){ ind.pop(); t.add(new Tok("DE", "", ln + 1)); }
                if(sp != ind.peek()) throw new PyError(ln + 1, "inconsistent indentation");
                i = sp;
            }
            while(i < s.length()){
                char c = s.charAt(i);
                if(c == ' '){ i++; continue; }
                if(c == '#') break;
                if(Character.isLetter(c) || c == '_'){
                    int j = i;
                    while(j < s.length() && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '_')) j++;
                    t.add(new Tok("N", s.substring(i, j), ln + 1)); i = j;
                }else if(Character.isDigit(c) || (c == '.' && i + 1 < s.length() && Character.isDigit(s.charAt(i + 1)))){
                    int j = i;
                    if(c == '0' && i + 1 < s.length() && (s.charAt(i + 1) == 'x' || s.charAt(i + 1) == 'X')){
                        j = i + 2;
                        while(j < s.length() && Character.digit(s.charAt(j), 16) >= 0) j++;
                        t.add(new Tok("#", String.valueOf((double)Long.parseLong(s.substring(i + 2, j), 16)), ln + 1));
                    }else{
                        while(j < s.length() && (Character.isDigit(s.charAt(j)) || s.charAt(j) == '.')) j++;
                        if(j < s.length() && (s.charAt(j) == 'e' || s.charAt(j) == 'E')){
                            int k = j + 1;
                            if(k < s.length() && (s.charAt(k) == '-' || s.charAt(k) == '+')) k++;
                            if(k < s.length() && Character.isDigit(s.charAt(k))){ j = k; while(j < s.length() && Character.isDigit(s.charAt(j))) j++; }
                        }
                        t.add(new Tok("#", s.substring(i, j), ln + 1));
                    }
                    i = j;
                }else if(c == '"' || c == '\''){
                    StringBuilder sb = new StringBuilder(); int j = i + 1; boolean closed = false;
                    while(j < s.length()){
                        char d = s.charAt(j);
                        if(d == '\\' && j + 1 < s.length()){
                            char n = s.charAt(j + 1);
                            sb.append(n == 'n' ? '\n' : n == 't' ? '\t' : n);
                            j += 2;
                        }else if(d == c){ closed = true; j++; break; }
                        else{ sb.append(d); j++; }
                    }
                    if(!closed) throw new PyError(ln + 1, "unterminated string");
                    t.add(new Tok("S", sb.toString(), ln + 1)); i = j;
                }else{
                    String op = String.valueOf(c);
                    if(i + 1 < s.length()){
                        String two = s.substring(i, i + 2);
                        for(String o : OPS2) if(o.equals(two)){ op = two; break; }
                    }
                    if("([{".indexOf(c) >= 0) depth++;
                    if(")]}".indexOf(c) >= 0) depth = Math.max(0, depth - 1);
                    if("+-*/%()[]{}<>=,.:!".indexOf(c) < 0) throw new PyError(ln + 1, "unexpected character '" + c + "'");
                    t.add(new Tok("O", op, ln + 1)); i += op.length();
                }
            }
            if(depth == 0) t.add(new Tok("NL", "", ln + 1));
        }
        while(ind.size() > 1){ ind.pop(); t.add(new Tok("DE", "", lines.length)); }
        t.add(new Tok("EOF", "", lines.length));
        return t;
    }

    // ---------------- узлы AST, нужные для присваивания ----------------
    static class NameE implements Expr{
        final String n; final int ln;
        NameE(String n, int ln){ this.n = n; this.ln = ln; }
        public Object ev(Env e){
            if(e.l != null && !(e.gl != null && e.gl.contains(n)) && e.l.containsKey(n)) return e.l.get(n);
            if(e.g.containsKey(n)) return e.g.get(n);
            throw new PyError(ln, "name '" + n + "' is not defined");
        }
    }
    static class IdxE implements Expr{
        final Expr o, i; final int ln;
        IdxE(Expr o, Expr i, int ln){ this.o = o; this.i = i; this.ln = ln; }
        public Object ev(Env e){ return index(o.ev(e), i.ev(e), ln); }
    }
    static class AttrE implements Expr{
        final Expr o; final String n; final int ln;
        AttrE(Expr o, String n, int ln){ this.o = o; this.n = n; this.ln = ln; }
        public Object ev(Env e){ return attr(o.ev(e), n, ln); }
    }

    static void setVar(Env e, String n, Object v){
        if(e.l != null && !(e.gl != null && e.gl.contains(n))) e.l.put(n, v); else e.g.put(n, v);
    }
    static void tick(Env e, int ln){
        Ctx c = e.c;
        if(++c.steps > c.limit) throw new PyError(ln, "instruction limit exceeded (" + c.limit + " per tick)");
        if((c.steps & 255) == 0 && System.nanoTime() > c.deadline) throw new PyError(ln, "execution timeout");
    }

    // ---------------- пользовательская функция ----------------
    static class UserFn implements PyFn{
        String name; List<String> params; Object[] defs; Stmt body; Env def;
        public Object call(Object... a){
            Ctx c = def.c;
            if(++c.depth > 40){ c.depth--; throw new PyError(0, "recursion too deep"); }
            try{
                Env e = new Env(); e.g = def.g; e.c = c; e.l = new HashMap<>();
                if(a.length > params.size()) throw new PyError(0, name + "() takes " + params.size() + " arguments but " + a.length + " given");
                for(int i = 0; i < params.size(); i++){
                    if(i < a.length) e.l.put(params.get(i), a[i]);
                    else if(defs[i] != NODEF) e.l.put(params.get(i), defs[i]);
                    else throw new PyError(0, name + "() missing argument '" + params.get(i) + "'");
                }
                body.ex(e);
                return null;
            }catch(Ret r){ return r.v; }
            finally{ c.depth--; }
        }
    }
    static final Object NODEF = new Object();

    // ---------------- парсер ----------------
    static class Parser{
        final List<Tok> t; int p = 0, defDepth = 0; boolean hasLoop;
        Parser(List<Tok> t){ this.t = t; }
        Tok pk(){ return t.get(p); }
        boolean isOp(String s){ Tok k = pk(); return k.type.equals("O") && k.text.equals(s); }
        boolean isKw(String s){ Tok k = pk(); return k.type.equals("N") && k.text.equals(s); }
        boolean accOp(String s){ if(isOp(s)){ p++; return true; } return false; }
        boolean accKw(String s){ if(isKw(s)){ p++; return true; } return false; }
        PyError err(String m){ return new PyError(pk().line, m); }
        void expOp(String s){ if(!accOp(s)) throw err("expected '" + s + "'"); }
        String ident(){
            Tok k = pk();
            if(!k.type.equals("N")) throw err("name expected");
            checkName(k.text, k.line); p++; return k.text;
        }
        static void checkName(String n, int ln){
            if(n.startsWith("__") || PySecurity.BANNED.contains(n)) throw new PyError(ln, "forbidden name: " + n);
        }
        void endLine(){
            if(pk().type.equals("NL")) p++;
            else if(!pk().type.equals("EOF") && !pk().type.equals("DE")) throw err("unexpected '" + pk().text + "'");
        }

        Stmt module(){
            List<Stmt> l = new ArrayList<>();
            while(!pk().type.equals("EOF")){
                if(pk().type.equals("IN")) throw err("unexpected indent");
                l.add(stmt());
            }
            return seq(l);
        }
        static Stmt seq(List<Stmt> l){
            Stmt[] a = l.toArray(new Stmt[0]);
            return e -> { for(Stmt s : a) s.ex(e); };
        }
        Stmt body(){
            expOp(":");
            if(pk().type.equals("NL")){
                p++;
                if(!pk().type.equals("IN")) throw err("expected an indented block");
                p++;
                List<Stmt> l = new ArrayList<>();
                while(!pk().type.equals("DE") && !pk().type.equals("EOF")) l.add(stmt());
                if(pk().type.equals("DE")) p++;
                return seq(l);
            }
            return stmt();
        }

        Stmt ifRest(int ln){
            Expr c = expr(); Stmt b = body(); Stmt el = null;
            if(accKw("elif")) el = ifRest(pk().line);
            else if(accKw("else")) el = body();
            final Stmt els = el;
            return e -> { tick(e, ln); if(truthy(c.ev(e))) b.ex(e); else if(els != null) els.ex(e); };
        }

        Stmt stmt(){
            Tok k = pk(); int ln = k.line;
            if(k.type.equals("N")){
                switch(k.text){
                    case "if": p++; return ifRest(ln);
                    case "while": {
                        p++; Expr c = expr(); Stmt b = body();
                        return e -> {
                            while(truthy(c.ev(e))){
                                tick(e, ln);
                                try{ b.ex(e); }catch(Brk x){ break; }catch(Cont x){ }
                            }
                        };
                    }
                    case "for": {
                        p++;
                        List<String> names = new ArrayList<>();
                        names.add(ident());
                        while(accOp(",")) names.add(ident());
                        if(!accKw("in")) throw err("'in' expected");
                        Expr it = expr(); Stmt b = body();
                        return e -> {
                            List<Object> items = iter(it.ev(e), ln);
                            for(Object x : items){
                                tick(e, ln);
                                if(names.size() == 1) setVar(e, names.get(0), x);
                                else{
                                    if(!(x instanceof List) || ((List<?>)x).size() != names.size()) throw new PyError(ln, "cannot unpack value");
                                    for(int i = 0; i < names.size(); i++) setVar(e, names.get(i), ((List<?>)x).get(i));
                                }
                                try{ b.ex(e); }catch(Brk q){ break; }catch(Cont q){ }
                            }
                        };
                    }
                    case "def": return def(ln);
                    case "return": {
                        p++;
                        Expr v = pk().type.equals("NL") ? null : expr();
                        endLine();
                        return e -> { tick(e, ln); throw new Ret(v == null ? null : v.ev(e)); };
                    }
                    case "break": p++; endLine(); return e -> { throw new Brk(); };
                    case "continue": p++; endLine(); return e -> { throw new Cont(); };
                    case "pass": p++; endLine(); return e -> tick(e, ln);
                    case "global": {
                        p++;
                        List<String> ns = new ArrayList<>(); ns.add(ident());
                        while(accOp(",")) ns.add(ident());
                        endLine();
                        return e -> { if(e.l != null){ if(e.gl == null) e.gl = new HashSet<>(); e.gl.addAll(ns); } };
                    }
                    case "import": {
                        p++;
                        String m = pk().text;
                        if(!PySecurity.MODULES.contains(m)) throw err("import of '" + m + "' is forbidden (allowed: math, random)");
                        p++; endLine();
                        return e -> { };
                    }
                    case "from": {
                        p++;
                        String m = pk().text;
                        if(!PySecurity.MODULES.contains(m)) throw err("import from '" + m + "' is forbidden (allowed: math, random)");
                        p++;
                        if(!accKw("import")) throw err("'import' expected");
                        List<String> ns = new ArrayList<>();
                        if(accOp("*")) ns = null; else{ ns.add(ident()); while(accOp(",")) ns.add(ident()); }
                        endLine();
                        final List<String> names = ns;
                        return e -> {
                            Object mod = e.g.get(m);
                            if(!(mod instanceof Module)) throw new PyError(ln, "module not available: " + m);
                            Module mm = (Module)mod;
                            if(names == null) for(Map.Entry<String, Object> en : mm.entrySet()) setVar(e, en.getKey(), en.getValue());
                            else for(String n : names){
                                if(!mm.containsKey(n)) throw new PyError(ln, "cannot import name '" + n + "'");
                                setVar(e, n, mm.get(n));
                            }
                        };
                    }
                    default: break;
                }
            }
            // выражение / присваивание
            Expr lhs = expr();
            if(pk().type.equals("O")){
                String op = pk().text;
                if(op.equals("=")){
                    p++;
                    Expr rhs = expr(); endLine();
                    return assign(lhs, rhs, ln);
                }
                if(op.length() == 2 && op.charAt(1) == '=' && "+-*/%".indexOf(op.charAt(0)) >= 0){
                    p++;
                    Expr rhs = expr(); endLine();
                    String bop = op.substring(0, 1);
                    Expr combined = e -> arith(bop, lhs.ev(e), rhs.ev(e), ln);
                    return assign(lhs, combined, ln);
                }
            }
            endLine();
            return e -> { tick(e, ln); lhs.ev(e); };
        }

        Stmt assign(Expr lhs, Expr rhs, int ln){
            if(lhs instanceof NameE){
                String n = ((NameE)lhs).n;
                return e -> { tick(e, ln); setVar(e, n, rhs.ev(e)); };
            }
            if(lhs instanceof IdxE){
                IdxE ie = (IdxE)lhs;
                return e -> {
                    tick(e, ln);
                    Object o = ie.o.ev(e), i = ie.i.ev(e), v = rhs.ev(e);
                    if(o instanceof List){
                        List<Object> l = (List<Object>)o;
                        int idx = (int)num(i, ln); if(idx < 0) idx += l.size();
                        if(idx < 0 || idx >= l.size()) throw new PyError(ln, "list index out of range");
                        l.set(idx, v);
                    }else if(o instanceof Map){ ((Map<Object, Object>)o).put(i, v); }
                    else throw new PyError(ln, "object does not support item assignment");
                };
            }
            throw new PyError(ln, "cannot assign to this expression");
        }

        Stmt def(int ln){
            p++;
            String name = ident();
            expOp("(");
            List<String> params = new ArrayList<>(); List<Expr> defs = new ArrayList<>();
            while(!isOp(")")){
                params.add(ident());
                defs.add(accOp("=") ? expr() : null);
                if(!accOp(",")) break;
            }
            expOp(")");
            if(defDepth == 0 && name.equals("loop")) hasLoop = true;
            defDepth++;
            Stmt b = body();
            defDepth--;
            return e -> {
                UserFn f = new UserFn();
                f.name = name; f.params = params; f.body = b; f.def = e;
                f.defs = new Object[params.size()];
                for(int i = 0; i < f.defs.length; i++) f.defs[i] = defs.get(i) == null ? NODEF : defs.get(i).ev(e);
                setVar(e, name, f);
            };
        }

        // --- выражения ---
        Expr expr(){
            Expr a = or();
            if(isKw("if")){
                int ln = pk().line; p++;
                Expr c = or();
                if(!accKw("else")) throw err("'else' expected in conditional expression");
                Expr b = expr();
                return e -> { tick(e, ln); return truthy(c.ev(e)) ? a.ev(e) : b.ev(e); };
            }
            return a;
        }
        Expr or(){
            Expr a = and();
            while(accKw("or")){
                Expr l = a, b = and();
                a = e -> { Object x = l.ev(e); return truthy(x) ? x : b.ev(e); };
            }
            return a;
        }
        Expr and(){
            Expr a = not();
            while(accKw("and")){
                Expr l = a, b = not();
                a = e -> { Object x = l.ev(e); return !truthy(x) ? x : b.ev(e); };
            }
            return a;
        }
        Expr not(){
            if(accKw("not")){ Expr a = not(); return e -> !truthy(a.ev(e)); }
            return cmp();
        }
        Expr cmp(){
            Expr a = add();
            while(true){
                Tok k = pk(); int ln = k.line; String op = null;
                if(k.type.equals("O") && (k.text.equals("==") || k.text.equals("!=") || k.text.equals("<") || k.text.equals(">") || k.text.equals("<=") || k.text.equals(">="))){ op = k.text; p++; }
                else if(isKw("in")){ op = "in"; p++; }
                else if(isKw("not") && t.get(p + 1).type.equals("N") && t.get(p + 1).text.equals("in")){ op = "not in"; p += 2; }
                else if(isKw("is")){ p++; op = accKw("not") ? "is not" : "is"; }
                if(op == null) return a;
                Expr l = a, b = add(); String o = op;
                a = e -> compare(o, l.ev(e), b.ev(e), ln);
            }
        }
        Expr add(){
            Expr a = mul();
            while(isOp("+") || isOp("-")){
                String op = pk().text; int ln = pk().line; p++;
                Expr l = a, b = mul();
                a = e -> { tick(e, ln); return arith(op, l.ev(e), b.ev(e), ln); };
            }
            return a;
        }
        Expr mul(){
            Expr a = unary();
            while(isOp("*") || isOp("/") || isOp("//") || isOp("%")){
                String op = pk().text; int ln = pk().line; p++;
                Expr l = a, b = unary();
                a = e -> { tick(e, ln); return arith(op, l.ev(e), b.ev(e), ln); };
            }
            return a;
        }
        Expr unary(){
            int ln = pk().line;
            if(accOp("-")){ Expr a = unary(); return e -> -num(a.ev(e), ln); }
            if(accOp("+")){ Expr a = unary(); return e -> num(a.ev(e), ln); }
            return pow();
        }
        Expr pow(){
            Expr a = postfix(); int ln = pk().line;
            if(accOp("**")){ Expr b = unary(); Expr l = a; return e -> Math.pow(num(l.ev(e), ln), num(b.ev(e), ln)); }
            return a;
        }
        Expr postfix(){
            Expr a = atom();
            while(true){
                int ln = pk().line;
                if(accOp("(")){
                    List<Expr> args = new ArrayList<>();
                    while(!isOp(")")){ args.add(expr()); if(!accOp(",")) break; }
                    expOp(")");
                    a = call(a, args, ln);
                }else if(accOp("[")){
                    Expr i = expr(); expOp("]");
                    a = new IdxE(a, i, ln);
                }else if(accOp(".")){
                    Tok n = pk();
                    if(!n.type.equals("N")) throw err("attribute name expected");
                    if(n.text.startsWith("_")) throw err("forbidden attribute: " + n.text);
                    p++;
                    a = new AttrE(a, n.text, ln);
                }else return a;
            }
        }
        Expr call(Expr f, List<Expr> args, int ln){
            Expr[] ar = args.toArray(new Expr[0]);
            return e -> {
                tick(e, ln);
                Object fv = f instanceof AttrE ? method(((AttrE)f).o.ev(e), ((AttrE)f).n, ln) : f.ev(e);
                if(!(fv instanceof PyFn)) throw new PyError(ln, "object is not callable");
                Object[] a = new Object[ar.length];
                for(int i = 0; i < a.length; i++) a[i] = ar[i].ev(e);
                try{ return norm(((PyFn)fv).call(a)); }
                catch(PyError | Flow x){ throw x; }
                catch(StackOverflowError x){ throw new PyError(ln, "recursion too deep"); }
                catch(RuntimeException x){ throw new PyError(ln, String.valueOf(x.getMessage() != null ? x.getMessage() : x)); }
            };
        }
        Expr atom(){
            Tok k = pk(); int ln = k.line;
            switch(k.type){
                case "#": { p++; final Double v = Double.parseDouble(k.text); return e -> v; }
                case "S": { p++; final String s = k.text; return e -> s; }
                case "N": {
                    p++;
                    switch(k.text){
                        case "True": return e -> Boolean.TRUE;
                        case "False": return e -> Boolean.FALSE;
                        case "None": return e -> null;
                        default:
                            checkName(k.text, ln);
                            switch(k.text){ case "if": case "else": case "elif": case "while": case "for": case "def": case "in": case "not": case "and": case "or": case "return": throw new PyError(ln, "invalid syntax near '" + k.text + "'"); default: }
                            return new NameE(k.text, ln);
                    }
                }
                case "O": {
                    if(accOp("(")){
                        if(accOp(")")) return e -> new ArrayList<Object>();
                        Expr a = expr();
                        if(isOp(",")){
                            List<Expr> items = new ArrayList<>(); items.add(a);
                            while(accOp(",")){ if(isOp(")")) break; items.add(expr()); }
                            expOp(")");
                            return listOf(items);
                        }
                        expOp(")");
                        return a;
                    }
                    if(accOp("[")){
                        List<Expr> items = new ArrayList<>();
                        while(!isOp("]")){ items.add(expr()); if(!accOp(",")) break; }
                        expOp("]");
                        return listOf(items);
                    }
                    if(accOp("{")){
                        List<Expr> ks = new ArrayList<>(), vs = new ArrayList<>();
                        while(!isOp("}")){ ks.add(expr()); expOp(":"); vs.add(expr()); if(!accOp(",")) break; }
                        expOp("}");
                        return e -> {
                            Map<Object, Object> m = new LinkedHashMap<>();
                            for(int i = 0; i < ks.size(); i++) m.put(ks.get(i).ev(e), vs.get(i).ev(e));
                            return m;
                        };
                    }
                }
                default: throw err("unexpected '" + (k.type.equals("NL") ? "end of line" : k.text) + "'");
            }
        }
        static Expr listOf(List<Expr> items){
            Expr[] a = items.toArray(new Expr[0]);
            return e -> { List<Object> l = new ArrayList<>(); for(Expr x : a) l.add(x.ev(e)); return l; };
        }
    }

    // ---------------- семантика значений ----------------
    public static Object norm(Object o){
        if(o instanceof Number) return ((Number)o).doubleValue();
        if(o instanceof Character) return String.valueOf(o);
        return o;
    }
    public static boolean truthy(Object o){
        if(o == null) return false;
        if(o instanceof Boolean) return (Boolean)o;
        if(o instanceof Number) return ((Number)o).doubleValue() != 0;
        if(o instanceof String) return !((String)o).isEmpty();
        if(o instanceof Collection) return !((Collection<?>)o).isEmpty();
        if(o instanceof Map) return !((Map<?, ?>)o).isEmpty();
        return true;
    }
    public static double num(Object o, int ln){
        if(o instanceof Number) return ((Number)o).doubleValue();
        if(o instanceof Boolean) return (Boolean)o ? 1 : 0;
        throw new PyError(ln, "number expected, got " + tname(o));
    }
    public static double num(Object o){ return num(o, 0); }
    static String tname(Object o){
        if(o == null) return "None";
        if(o instanceof String) return "str";
        if(o instanceof List) return "list";
        if(o instanceof Map) return "dict";
        return o.getClass().getSimpleName();
    }
    public static String str(Object o){
        if(o == null) return "None";
        if(o instanceof Boolean) return (Boolean)o ? "True" : "False";
        if(o instanceof Number){
            double d = ((Number)o).doubleValue();
            if(d == Math.rint(d) && Math.abs(d) < 1e15) return String.valueOf((long)d);
            return String.valueOf(d);
        }
        if(o instanceof String) return (String)o;
        if(o instanceof List){
            StringBuilder sb = new StringBuilder("[");
            boolean f = true;
            for(Object x : (List<?>)o){ if(!f) sb.append(", "); f = false; sb.append(x instanceof String ? "'" + x + "'" : str(x)); }
            return sb.append("]").toString();
        }
        if(o instanceof Map){
            StringBuilder sb = new StringBuilder("{");
            boolean f = true;
            for(Map.Entry<?, ?> x : ((Map<?, ?>)o).entrySet()){
                if(!f) sb.append(", "); f = false;
                sb.append(x.getKey() instanceof String ? "'" + x.getKey() + "'" : str(x.getKey())).append(": ")
                  .append(x.getValue() instanceof String ? "'" + x.getValue() + "'" : str(x.getValue()));
            }
            return sb.append("}").toString();
        }
        return String.valueOf(o);
    }
    static boolean eq(Object a, Object b){
        if(a == null || b == null) return a == b;
        if((a instanceof Number || a instanceof Boolean) && (b instanceof Number || b instanceof Boolean)) return num(a) == num(b);
        return a.equals(b);
    }
    static Object compare(String op, Object a, Object b, int ln){
        switch(op){
            case "==": return eq(a, b);
            case "!=": return !eq(a, b);
            case "is": return a == b || eq(a, b);
            case "is not": return !(a == b || eq(a, b));
            case "in": case "not in": {
                boolean r;
                if(b instanceof String) r = a instanceof String && ((String)b).contains((String)a);
                else if(b instanceof Map) r = ((Map<?, ?>)b).containsKey(a);
                else if(b instanceof Collection){ r = false; for(Object x : (Collection<?>)b) if(eq(x, a)){ r = true; break; } }
                else throw new PyError(ln, "argument of 'in' is not iterable");
                return op.equals("in") == r;
            }
            default:
                int c;
                if(a instanceof String && b instanceof String) c = ((String)a).compareTo((String)b);
                else c = Double.compare(num(a, ln), num(b, ln));
                switch(op){ case "<": return c < 0; case ">": return c > 0; case "<=": return c <= 0; default: return c >= 0; }
        }
    }
    @SuppressWarnings("unchecked")
    static Object arith(String op, Object x, Object y, int ln){
        if(op.equals("+")){
            if(x instanceof String && y instanceof String) return (String)x + (String)y;
            if(x instanceof String || y instanceof String) throw new PyError(ln, "cannot add str and " + tname(x instanceof String ? y : x) + " (use str())");
            if(x instanceof List && y instanceof List){ List<Object> r = new ArrayList<>((List<Object>)x); r.addAll((List<Object>)y); return r; }
        }
        if(op.equals("*") && x instanceof String && y instanceof Number){
            int n = (int)Math.max(0, ((Number)y).doubleValue());
            if(n * (long)((String)x).length() > 4000) throw new PyError(ln, "string too long");
            StringBuilder sb = new StringBuilder(); for(int i = 0; i < n; i++) sb.append((String)x); return sb.toString();
        }
        if(op.equals("*") && x instanceof List && y instanceof Number){
            int n = (int)Math.max(0, ((Number)y).doubleValue());
            if(n * (long)((List<Object>)x).size() > 100000) throw new PyError(ln, "list too long");
            List<Object> r = new ArrayList<>(); for(int i = 0; i < n; i++) r.addAll((List<Object>)x); return r;
        }
        double a = num(x, ln), b = num(y, ln);
        switch(op){
            case "+": return a + b;
            case "-": return a - b;
            case "*": return a * b;
            case "/": if(b == 0) throw new PyError(ln, "division by zero"); return a / b;
            case "//": if(b == 0) throw new PyError(ln, "division by zero"); return Math.floor(a / b);
            case "%": if(b == 0) throw new PyError(ln, "modulo by zero"); return a - Math.floor(a / b) * b;
            default: throw new PyError(ln, "bad operator " + op);
        }
    }
    @SuppressWarnings("unchecked")
    static Object index(Object o, Object i, int ln){
        if(o instanceof List){
            List<Object> l = (List<Object>)o;
            int idx = (int)num(i, ln); if(idx < 0) idx += l.size();
            if(idx < 0 || idx >= l.size()) throw new PyError(ln, "list index out of range");
            return l.get(idx);
        }
        if(o instanceof String){
            String s = (String)o; int idx = (int)num(i, ln); if(idx < 0) idx += s.length();
            if(idx < 0 || idx >= s.length()) throw new PyError(ln, "string index out of range");
            return String.valueOf(s.charAt(idx));
        }
        if(o instanceof Map){
            Map<Object, Object> m = (Map<Object, Object>)o;
            if(!m.containsKey(i)) throw new PyError(ln, "KeyError: " + str(i));
            return m.get(i);
        }
        throw new PyError(ln, tname(o) + " is not subscriptable");
    }
    static List<Object> iter(Object o, int ln){
        if(o instanceof List) return new ArrayList<>((List<?>)o);
        if(o instanceof Map) return new ArrayList<>(((Map<?, ?>)o).keySet());
        if(o instanceof String){ List<Object> r = new ArrayList<>(); for(char c : ((String)o).toCharArray()) r.add(String.valueOf(c)); return r; }
        throw new PyError(ln, tname(o) + " is not iterable");
    }
    static Object attr(Object o, String n, int ln){
        if(o instanceof Module){
            Module m = (Module)o;
            if(!m.containsKey(n)) throw new PyError(ln, "module has no attribute '" + n + "'");
            return m.get(n);
        }
        if(o instanceof List || o instanceof Map || o instanceof String) return method(o, n, ln);
        Object v = attrHook == null ? null : attrHook.apply(o, n);
        if(v == null) throw new PyError(ln, "object has no attribute '" + n + "'");
        return v;
    }
    @SuppressWarnings("unchecked")
    static Object method(Object o, String n, int ln){
        if(o instanceof Module) return attr(o, n, ln);
        if(o instanceof List){
            List<Object> l = (List<Object>)o;
            switch(n){
                case "append": return (PyFn)a -> { if(l.size() >= 100000) throw new PyError(ln, "list too long"); l.add(norm(a[0])); return null; };
                case "pop": return (PyFn)a -> { if(l.isEmpty()) throw new PyError(ln, "pop from empty list"); int i = a.length > 0 ? (int)num(a[0]) : l.size() - 1; if(i < 0) i += l.size(); return l.remove(i); };
                case "insert": return (PyFn)a -> { l.add((int)Math.max(0, Math.min(l.size(), num(a[0]))), norm(a[1])); return null; };
                case "clear": return (PyFn)a -> { l.clear(); return null; };
                case "reverse": return (PyFn)a -> { Collections.reverse(l); return null; };
                case "sort": return (PyFn)a -> { l.sort(MiniPy::cmpAny); return null; };
                case "index": return (PyFn)a -> { for(int i = 0; i < l.size(); i++) if(eq(l.get(i), a[0])) return (double)i; throw new PyError(ln, "value not in list"); };
                case "count": return (PyFn)a -> { int c = 0; for(Object x : l) if(eq(x, a[0])) c++; return (double)c; };
                default: break;
            }
        }else if(o instanceof Map){
            Map<Object, Object> m = (Map<Object, Object>)o;
            switch(n){
                case "get": return (PyFn)a -> m.containsKey(a[0]) ? m.get(a[0]) : (a.length > 1 ? a[1] : null);
                case "keys": return (PyFn)a -> new ArrayList<Object>(m.keySet());
                case "values": return (PyFn)a -> new ArrayList<Object>(m.values());
                case "items": return (PyFn)a -> { List<Object> r = new ArrayList<>(); for(Map.Entry<Object, Object> e : m.entrySet()){ List<Object> p = new ArrayList<>(); p.add(e.getKey()); p.add(e.getValue()); r.add(p); } return r; };
                case "pop": return (PyFn)a -> m.containsKey(a[0]) ? m.remove(a[0]) : (a.length > 1 ? a[1] : null);
                case "clear": return (PyFn)a -> { m.clear(); return null; };
                default: break;
            }
        }else if(o instanceof String){
            String s = (String)o;
            switch(n){
                case "upper": return (PyFn)a -> s.toUpperCase();
                case "lower": return (PyFn)a -> s.toLowerCase();
                case "strip": return (PyFn)a -> s.trim();
                case "startswith": return (PyFn)a -> s.startsWith(str(a[0]));
                case "endswith": return (PyFn)a -> s.endsWith(str(a[0]));
                case "find": return (PyFn)a -> (double)s.indexOf(str(a[0]));
                case "replace": return (PyFn)a -> s.replace(str(a[0]), str(a[1]));
                case "split": return (PyFn)a -> { List<Object> r = new ArrayList<>(); String sep = a.length > 0 ? str(a[0]) : " "; for(String x : s.split(java.util.regex.Pattern.quote(sep), -1)) r.add(x); return r; };
                case "join": return (PyFn)a -> { StringBuilder sb = new StringBuilder(); boolean f = true; for(Object x : iter(a[0], ln)){ if(!f) sb.append(s); f = false; sb.append(str(x)); } return sb.toString(); };
                default: break;
            }
        }
        Object v = attrHook == null ? null : attrHook.apply(o, n);
        if(v != null) return v;
        throw new PyError(ln, tname(o) + " has no method '" + n + "'");
    }
    @SuppressWarnings("unchecked")
    static int cmpAny(Object a, Object b){
        if(a instanceof String && b instanceof String) return ((String)a).compareTo((String)b);
        return Double.compare(num(a), num(b));
    }

    // ---------------- встроенные функции и модули ----------------
    private static Module math1(Module m, String n, DoubleUnaryOperator f){ m.put(n, (PyFn)a -> f.applyAsDouble(num(a[0]))); return m; }

    private void installBuiltins(){
        g.put("len", (PyFn)a -> {
            Object o = a[0];
            if(o instanceof String) return (double)((String)o).length();
            if(o instanceof Collection) return (double)((Collection<?>)o).size();
            if(o instanceof Map) return (double)((Map<?, ?>)o).size();
            throw new PyError(0, "object has no len()");
        });
        g.put("range", (PyFn)a -> {
            double s = 0, e, st = 1;
            if(a.length == 1) e = num(a[0]); else{ s = num(a[0]); e = num(a[1]); if(a.length > 2) st = num(a[2]); }
            if(st == 0) throw new PyError(0, "range() step must not be zero");
            List<Object> r = new ArrayList<>();
            for(double i = s; st > 0 ? i < e : i > e; i += st){ if(r.size() >= 100000) throw new PyError(0, "range too large"); r.add(i); }
            return r;
        });
        g.put("abs", (PyFn)a -> Math.abs(num(a[0])));
        g.put("int", (PyFn)a -> {
            if(a[0] instanceof String) return (double)(long)Double.parseDouble(((String)a[0]).trim());
            double d = num(a[0]); return d < 0 ? Math.ceil(d) : Math.floor(d);
        });
        g.put("float", (PyFn)a -> a[0] instanceof String ? Double.parseDouble(((String)a[0]).trim()) : num(a[0]));
        g.put("str", (PyFn)a -> str(a.length > 0 ? a[0] : ""));
        g.put("bool", (PyFn)a -> a.length > 0 && truthy(a[0]));
        g.put("round", (PyFn)a -> {
            double d = num(a[0]);
            if(a.length > 1){ double k = Math.pow(10, num(a[1])); return Math.rint(d * k) / k; }
            return Math.rint(d);
        });
        g.put("sum", (PyFn)a -> { double s = 0; for(Object x : iter(a[0], 0)) s += num(x); return s; });
        g.put("sorted", (PyFn)a -> { List<Object> l = iter(a[0], 0); l.sort(MiniPy::cmpAny); return l; });
        g.put("list", (PyFn)a -> a.length == 0 ? new ArrayList<Object>() : iter(a[0], 0));
        g.put("enumerate", (PyFn)a -> {
            List<Object> r = new ArrayList<>(); int i = 0;
            for(Object x : iter(a[0], 0)){ List<Object> p = new ArrayList<>(); p.add((double)i++); p.add(x); r.add(p); }
            return r;
        });
        g.put("min", (PyFn)a -> minmax(a, true));
        g.put("max", (PyFn)a -> minmax(a, false));

        Module math = new Module();
        math.put("pi", Math.PI); math.put("e", Math.E);
        math1(math, "sin", Math::sin); math1(math, "cos", Math::cos); math1(math, "tan", Math::tan);
        math1(math, "asin", Math::asin); math1(math, "acos", Math::acos); math1(math, "atan", Math::atan);
        math1(math, "sqrt", Math::sqrt); math1(math, "floor", Math::floor); math1(math, "ceil", Math::ceil);
        math1(math, "log10", Math::log10); math1(math, "exp", Math::exp); math1(math, "fabs", Math::abs);
        math1(math, "degrees", Math::toDegrees); math1(math, "radians", Math::toRadians);
        math.put("log", (PyFn)a -> a.length > 1 ? Math.log(num(a[0])) / Math.log(num(a[1])) : Math.log(num(a[0])));
        math.put("pow", (PyFn)a -> Math.pow(num(a[0]), num(a[1])));
        math.put("atan2", (PyFn)a -> Math.atan2(num(a[0]), num(a[1])));
        math.put("hypot", (PyFn)a -> Math.hypot(num(a[0]), num(a[1])));
        g.put("math", math);

        Module random = new Module();
        random.put("random", (PyFn)a -> rnd.nextDouble());
        random.put("uniform", (PyFn)a -> num(a[0]) + rnd.nextDouble() * (num(a[1]) - num(a[0])));
        random.put("randint", (PyFn)a -> { long lo = (long)num(a[0]), hi = (long)num(a[1]); return (double)(lo + (long)(rnd.nextDouble() * (hi - lo + 1))); });
        random.put("choice", (PyFn)a -> { List<Object> l = iter(a[0], 0); if(l.isEmpty()) throw new PyError(0, "choice from empty sequence"); return l.get(rnd.nextInt(l.size())); });
        g.put("random", random);
    }
    private static Object minmax(Object[] a, boolean min){
        List<Object> l = a.length == 1 ? iter(a[0], 0) : Arrays.asList(a);
        if(l.isEmpty()) throw new PyError(0, "empty sequence");
        Object best = l.get(0);
        for(Object x : l){ int c = cmpAny(x, best); if(min ? c < 0 : c > 0) best = x; }
        return best;
    }
}
