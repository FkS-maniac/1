package pylogic.ui;

import java.util.*;
import java.util.regex.*;

/** Подсветка синтаксиса Python в разметке Arc ([#rrggbb]текст[]) и нумерация строк. */
public class PySyntax{
    static final Set<String> KW = new HashSet<>(Arrays.asList("if","elif","else","while","for","in","def","return","break","continue","pass","global","import","from","and","or","not","is","True","False","None"));
    static final Set<String> BUILTIN = new HashSet<>(Arrays.asList("print","len","range","min","max","abs","int","float","str","round","sum","sorted","list","bool","enumerate"));
    static final Pattern TOKEN = Pattern.compile("(#.*)|(\"[^\"\\n]*\"?|'[^'\\n]*'?)|(\\b\\d+\\.?\\d*\\b)|([A-Za-z_][A-Za-z_0-9]*)");

    public static String esc(String s){ return s.replace("[", "[["); }

    public static String highlight(String code){
        StringBuilder out = new StringBuilder();
        String[] lines = code.split("\n", -1);
        for(int i = 0; i < lines.length; i++){
            out.append("[gray]").append(String.format("%3d ", i + 1)).append("[]");
            String l = lines[i];
            Matcher m = TOKEN.matcher(l);
            int pos = 0;
            while(m.find()){
                out.append(esc(l.substring(pos, m.start())));
                String t = m.group();
                String col = null;
                if(m.group(1) != null) col = "#7f8c8d";
                else if(m.group(2) != null) col = "#98c379";
                else if(m.group(3) != null) col = "#d19a66";
                else if(KW.contains(t)) col = "#c678dd";
                else if(BUILTIN.contains(t) || pylogic.ui.PyDocs.has(t)) col = "#61afef";
                if(col != null) out.append("[").append(col).append("]").append(esc(t)).append("[]");
                else out.append(esc(t));
                pos = m.end();
            }
            out.append(esc(l.substring(pos)));
            if(i < lines.length - 1) out.append('\n');
        }
        return out.toString();
    }

    /** Отступ следующей строки: отступ текущей + 4 после двоеточия. */
    public static String indentFor(String line){
        int sp = 0;
        while(sp < line.length() && line.charAt(sp) == ' ') sp++;
        String t = line;
        int h = t.indexOf('#'); if(h >= 0) t = t.substring(0, h);
        t = t.trim();
        int n = sp + (t.endsWith(":") ? 4 : 0);
        StringBuilder sb = new StringBuilder();
        for(int i = 0; i < n; i++) sb.append(' ');
        return sb.toString();
    }
}
