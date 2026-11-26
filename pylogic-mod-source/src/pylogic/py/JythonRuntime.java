package pylogic.py;

import java.io.File;
import java.lang.reflect.Method;
import java.net.*;
import java.util.*;

/**
 * Рантайм на Jython (standalone jar грузится в отдельном URLClassLoader через reflection,
 * поэтому мод компилируется и без Jython). На Android (Dalvik/ART) jar без dex не загрузится -
 * тогда фабрика откатывается на MiniPy.
 * Лимит инструкций - через sys.settrace (счётчик строк).
 */
public class JythonRuntime implements PyRuntime{
    private Object interp;
    private Method mExec, mSet, mGet;
    private String code = "";
    private boolean hasLoop;
    private final Bridge bridge = new Bridge();

    /** Мост: Python-обёртки вызывают Java-функции API по имени. */
    public static class Bridge{
        public final Map<String, PyFn> fns = new HashMap<>();
        public Object call(String n, List<Object> args){
            PyFn f = fns.get(n);
            Object[] a = new Object[args.size()];
            for(int i = 0; i < a.length; i++){
                Object o = args.get(i);
                a[i] = o instanceof Number ? (Object)((Number)o).doubleValue() : o;
            }
            return f.call(a);
        }
    }

    public static JythonRuntime create(File jar) throws Exception{
        JythonRuntime r = new JythonRuntime();
        URLClassLoader cl = new URLClassLoader(new URL[]{jar.toURI().toURL()}, JythonRuntime.class.getClassLoader());
        Class<?> c = Class.forName("org.python.util.PythonInterpreter", true, cl);
        r.interp = c.getConstructor().newInstance();
        r.mExec = c.getMethod("exec", String.class);
        r.mSet = c.getMethod("set", String.class, Object.class);
        r.mGet = c.getMethod("get", String.class);
        return r;
    }

    private void exec(String s){
        try{ mExec.invoke(interp, s); }
        catch(java.lang.reflect.InvocationTargetException e){ throw convert(e.getCause()); }
        catch(Exception e){ throw new PyError(0, e.toString()); }
    }

    private PyError convert(Throwable t){
        String m = String.valueOf(t);
        int line = 0;
        java.util.regex.Matcher mm = java.util.regex.Pattern.compile("line (\\d+)").matcher(m);
        if(mm.find()) line = Math.max(0, Integer.parseInt(mm.group(1)) - 1);
        return new PyError(line, m.replace('\n', ' '));
    }

    @Override public void load(String code, Map<String, Object> globals, int stepLimit){
        PySecurity.check(code);
        this.code = code;
        StringBuilder pre = new StringBuilder();
        pre.append("from __future__ import print_function\nimport sys, math, random\n");
        pre.append("class _NS(object):\n    def __init__(self, d):\n        for k in d.keySet(): self.__dict__[k] = d.get(k)\n");
        pre.append("def _mk(n):\n    def f(*a): return _b.call(n, list(a))\n    return f\n");
        pre.append("_cnt = [0, 0]\ndef _tr(fr, ev, arg):\n    _cnt[0] += 1\n    if _cnt[0] > _cnt[1]: raise RuntimeError('instruction limit exceeded')\n    return _tr\n");
        try{
            mSet.invoke(interp, "_b", bridge);
            for(Map.Entry<String, Object> e : globals.entrySet()){
                String k = e.getKey(); Object v = e.getValue();
                if(k.equals("math") || k.equals("random")) continue;
                if(v instanceof PyFn){ bridge.fns.put(k, (PyFn)v); pre.append(k).append(" = _mk('").append(k).append("')\n"); }
                else if(v instanceof MiniPy.Module){ mSet.invoke(interp, "_m_" + k, v); pre.append(k).append(" = _NS(_m_").append(k).append(")\n"); }
                else mSet.invoke(interp, k, v);
            }
        }catch(Exception e){ throw new PyError(0, e.toString()); }
        exec(pre.toString());
        exec("_cnt[0] = 0\n_cnt[1] = " + stepLimit + "\nsys.settrace(_tr)");
        try{ exec("from __future__ import print_function\n" + code); }finally{ exec("sys.settrace(None)"); }
        hasLoop = false;
        try{ hasLoop = mGet.invoke(interp, "loop") != null; }catch(Exception ignored){}
    }

    private void guarded(String src, int limit){
        exec("_cnt[0] = 0\n_cnt[1] = " + limit + "\nsys.settrace(_tr)");
        try{ exec(src); }finally{ exec("sys.settrace(None)"); }
    }

    @Override public void setup(int limit){
        try{ if(mGet.invoke(interp, "setup") != null) guarded("setup()", limit); }
        catch(PyError e){ throw e; }
        catch(Exception e){ throw new PyError(0, e.toString()); }
    }
    @Override public void cycle(int limit){
        if(hasLoop) guarded("loop()", limit);
        else guarded("from __future__ import print_function\n" + code, limit);
    }
    @Override public void set(String name, Object v){
        try{ mSet.invoke(interp, name, v); }catch(Exception ignored){}
    }
    @Override public String name(){ return "Jython"; }
}
