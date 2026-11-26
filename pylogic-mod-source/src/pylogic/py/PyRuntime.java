package pylogic.py;

import java.util.Map;

/** Единый интерфейс интерпретатора Python (Jython или встроенный MiniPy). */
public interface PyRuntime{
    /** Проверяет и компилирует код, определяет функции. globals - API и встроенные переменные. */
    void load(String code, Map<String, Object> globals, int stepLimit) throws PyError;
    /** Вызывает setup(), если она определена. */
    void setup(int stepLimit) throws PyError;
    /** Один цикл: loop() если определена, иначе повторный запуск всего скрипта. */
    void cycle(int stepLimit) throws PyError;
    /** Установка переменной в глобальную область. */
    void set(String name, Object value);
    String name();
}
