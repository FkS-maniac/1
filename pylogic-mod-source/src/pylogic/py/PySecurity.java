package pylogic.py;

import java.util.*;
import java.util.regex.*;

/** Проверка исходника перед запуском (для Jython; MiniPy проверяет сам при разборе). */
public class PySecurity{
    public static final int MAX_CODE = 8000;
    public static final Set<String> BANNED = new HashSet<>(Arrays.asList(
        "eval","exec","execfile","open","file","__import__","compile","getattr","setattr","delattr","globals","locals",
        "vars","input","raw_input","exit","quit","breakpoint","dir","type","object","help","reload","os","sys","subprocess","java","javax","org","socket"));
    public static final Set<String> MODULES = new HashSet<>(Arrays.asList("math", "random"));
    static final Pattern IDENT = Pattern.compile("[A-Za-z_][A-Za-z_0-9]*");
    static final Pattern IMPORT = Pattern.compile("^\\s*(import|from)\\s+([A-Za-z_][A-Za-z_0-9.]*)", Pattern.MULTILINE);

    public static void check(String code){
        if(code.length() > MAX_CODE) throw new PyError(0, "code too long (max " + MAX_CODE + ")");
        String[] lines = code.split("\n", -1);
        for(int i = 0; i < lines.length; i++){
            String l = lines[i];
            int h = l.indexOf('#'); if(h >= 0) l = l.substring(0, h);
            Matcher m = IMPORT.matcher(l);
            if(m.find() && !MODULES.contains(m.group(2))) throw new PyError(i + 1, "import of '" + m.group(2) + "' is forbidden (allowed: math, random)");
            Matcher id = IDENT.matcher(l);
            while(id.find()){
                String s = id.group();
                if(s.startsWith("__") || BANNED.contains(s)) throw new PyError(i + 1, "forbidden name: " + s);
            }
        }
    }
}
