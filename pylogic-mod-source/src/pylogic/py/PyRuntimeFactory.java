package pylogic.py;

import java.io.File;

/** Создаёт рантайм: Jython если доступен (и разрешён), иначе встроенный MiniPy. */
public class PyRuntimeFactory{
    public static String lastInfo = "";
    public static PyRuntime create(boolean preferJython, File jythonJar){
        if(preferJython && jythonJar != null && jythonJar.exists()){
            try{
                PyRuntime r = JythonRuntime.create(jythonJar);
                lastInfo = "Jython";
                return r;
            }catch(Throwable t){
                lastInfo = "Jython unavailable (" + t + "), using MiniPy";
            }
        }else lastInfo = "MiniPy";
        return new MiniPy();
    }
}
