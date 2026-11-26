package pylogic.py;

/** Ошибка выполнения / компиляции Python-кода. Содержит номер строки. */
public class PyError extends RuntimeException{
    public final int line;
    public PyError(int line, String msg){ super(msg); this.line = line; }
    @Override public String toString(){ return (line > 0 ? "line " + line + ": " : "") + getMessage(); }
}
