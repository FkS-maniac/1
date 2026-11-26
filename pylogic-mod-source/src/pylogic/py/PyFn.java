package pylogic.py;

/** Вызываемая из Python функция (встроенная или пользовательская). */
public interface PyFn{
    Object call(Object... args);
}
